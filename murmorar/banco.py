"""Banco de dados em arquivo JSON único.

- Lock exclusivo (arquivo .lock): impede duas instâncias gravando o mesmo banco.
- Gravação atômica: escreve em .tmp, fsync e substitui o original com os.replace.
- Transação: snapshot antes da operação; qualquer exceção restaura o estado anterior.
- Leituras e retornos são cópias: nada fora de `escrever` altera o estado persistido.
"""
from __future__ import annotations

import copy
import json
import os
import threading
from datetime import date
from decimal import Decimal
from pathlib import Path
from typing import Any, Callable, Optional, TypeVar

from murmorar.modelo import (Competencia, Contrato, DadosBancarios, Endereco, Fatura, FormaPagamento, Imovel,
                             IndiceReajuste, Inquilino, Padrao, Proprietario, Recebimento, TipoConta, TipoImovel,
                             TipoMulta)

VERSAO_ATUAL = 1
T = TypeVar("T")


class Database:
    def __init__(self) -> None:
        self.versao = VERSAO_ATUAL
        self.sequencias: dict[str, int] = {}
        self.proprietarios: list[Proprietario] = []
        self.inquilinos: list[Inquilino] = []
        self.imoveis: list[Imovel] = []
        self.contratos: list[Contrato] = []
        self.faturas: list[Fatura] = []
        # índice -> competência ISO -> % acumulado em 12 meses
        self.indices: dict[str, dict[str, Decimal]] = {}

    def proximo_id(self, sequencia: str) -> int:
        self.sequencias[sequencia] = self.sequencias.get(sequencia, 0) + 1
        return self.sequencias[sequencia]

    def taxa(self, indice: IndiceReajuste, comp: Competencia) -> Optional[Decimal]:
        return self.indices.get(indice.value, {}).get(comp.iso())


# ---------------- serialização ----------------

def _data(d: Optional[date]) -> Optional[str]:
    return d.isoformat() if d else None


def _ler_data(s: Optional[str]) -> Optional[date]:
    return date.fromisoformat(s) if s else None


def _pessoa_dict(p) -> dict[str, Any]:
    return {"id": p.id, "nome": p.nome, "cpf": p.cpf, "rg": p.rg,
            "data_nascimento": _data(p.data_nascimento), "email": p.email, "telefones": list(p.telefones)}


def _pessoa_kwargs(d: dict[str, Any]) -> dict[str, Any]:
    return {"id": d["id"], "nome": d["nome"], "cpf": d["cpf"], "rg": d["rg"],
            "data_nascimento": _ler_data(d["data_nascimento"]), "email": d.get("email"),
            "telefones": d.get("telefones", [])}


def para_dict(db: Database) -> dict[str, Any]:
    return {
        "versao": db.versao,
        "sequencias": db.sequencias,
        "proprietarios": [
            {**_pessoa_dict(p), "dados_bancarios": {
                "banco": p.dados_bancarios.banco, "agencia": p.dados_bancarios.agencia,
                "conta": p.dados_bancarios.conta, "tipo_conta": p.dados_bancarios.tipo_conta.value}}
            for p in db.proprietarios],
        "inquilinos": [_pessoa_dict(i) for i in db.inquilinos],
        "imoveis": [
            {"id": i.id, "endereco": vars(i.endereco).copy(), "quartos": i.quartos, "banheiros": i.banheiros,
             "vagas_garagem": i.vagas_garagem, "andar": i.andar, "padrao": i.padrao.value, "tipo": i.tipo.value,
             "area_construida": i.area_construida, "descricao": i.descricao, "proprietario_id": i.proprietario_id}
            for i in db.imoveis],
        "contratos": [
            {"id": c.id, "imovel_id": c.imovel_id, "inquilino_id": c.inquilino_id, "valor_mensal": str(c.valor_mensal),
             "data_inicio": _data(c.data_inicio), "duracao_meses": c.duracao_meses,
             "indice_reajuste": c.indice_reajuste.value, "tipo_multa": c.tipo_multa.value,
             "valor_multa": str(c.valor_multa), "dia_vencimento": c.dia_vencimento,
             "data_desocupacao": _data(c.data_desocupacao)}
            for c in db.contratos],
        "faturas": [
            {"id": f.id, "contrato_id": f.contrato_id, "competencia": f.competencia.iso(),
             "data_vencimento": _data(f.data_vencimento), "valor_aluguel": str(f.valor_aluguel),
             "valor_multa": str(f.valor_multa),
             "recebimento": None if f.recebimento is None else {
                 "data_pagamento": _data(f.recebimento.data_pagamento),
                 "valor_pago": str(f.recebimento.valor_pago),
                 "forma_pagamento": f.recebimento.forma_pagamento.value}}
            for f in db.faturas],
        "indices": {idx: {comp: str(v) for comp, v in sorted(tabela.items())} for idx, tabela in db.indices.items()},
    }


def de_dict(d: dict[str, Any]) -> Database:
    if d.get("versao", 0) > VERSAO_ATUAL:
        raise RuntimeError(f"Versão do banco ({d['versao']}) mais nova que a aplicação")
    db = Database()
    db.sequencias = dict(d.get("sequencias", {}))
    db.proprietarios = [
        Proprietario(**_pessoa_kwargs(p), dados_bancarios=DadosBancarios(
            banco=p["dados_bancarios"]["banco"], agencia=p["dados_bancarios"]["agencia"],
            conta=p["dados_bancarios"]["conta"], tipo_conta=TipoConta(p["dados_bancarios"]["tipo_conta"])))
        for p in d.get("proprietarios", [])]
    db.inquilinos = [Inquilino(**_pessoa_kwargs(i)) for i in d.get("inquilinos", [])]
    db.imoveis = [
        Imovel(id=i["id"], endereco=Endereco(**i["endereco"]), quartos=i["quartos"], banheiros=i["banheiros"],
               vagas_garagem=i["vagas_garagem"], andar=i["andar"], padrao=Padrao(i["padrao"]),
               tipo=TipoImovel(i["tipo"]), area_construida=i["area_construida"], descricao=i.get("descricao", ""),
               proprietario_id=i["proprietario_id"])
        for i in d.get("imoveis", [])]
    db.contratos = [
        Contrato(id=c["id"], imovel_id=c["imovel_id"], inquilino_id=c["inquilino_id"],
                 valor_mensal=Decimal(c["valor_mensal"]), data_inicio=_ler_data(c["data_inicio"]),
                 duracao_meses=c["duracao_meses"], indice_reajuste=IndiceReajuste(c["indice_reajuste"]),
                 tipo_multa=TipoMulta(c["tipo_multa"]), valor_multa=Decimal(c["valor_multa"]),
                 dia_vencimento=c["dia_vencimento"], data_desocupacao=_ler_data(c.get("data_desocupacao")))
        for c in d.get("contratos", [])]
    db.faturas = [
        Fatura(id=f["id"], contrato_id=f["contrato_id"], competencia=Competencia.parse(f["competencia"]),
               data_vencimento=_ler_data(f["data_vencimento"]), valor_aluguel=Decimal(f["valor_aluguel"]),
               valor_multa=Decimal(f["valor_multa"]),
               recebimento=None if f.get("recebimento") is None else Recebimento(
                   data_pagamento=_ler_data(f["recebimento"]["data_pagamento"]),
                   valor_pago=Decimal(f["recebimento"]["valor_pago"]),
                   forma_pagamento=FormaPagamento(f["recebimento"]["forma_pagamento"])))
        for f in d.get("faturas", [])]
    db.indices = {idx: {comp: Decimal(v) for comp, v in tabela.items()} for idx, tabela in d.get("indices", {}).items()}
    return db


# ---------------- lock de arquivo (Windows e Unix) ----------------

def _travar(arquivo) -> bool:
    try:
        if os.name == "nt":
            import msvcrt
            arquivo.seek(0)
            msvcrt.locking(arquivo.fileno(), msvcrt.LK_NBLCK, 1)
        else:
            import fcntl
            fcntl.flock(arquivo.fileno(), fcntl.LOCK_EX | fcntl.LOCK_NB)
        return True
    except OSError:
        return False


class JsonStore:
    def __init__(self, caminho: str | Path) -> None:
        self.caminho = Path(caminho).resolve()
        self.caminho.parent.mkdir(parents=True, exist_ok=True)
        self._tmp = self.caminho.with_name(self.caminho.name + ".tmp")
        self._mutex = threading.RLock()
        self._lock = open(self.caminho.with_name(self.caminho.name + ".lock"), "a+b")
        if not _travar(self._lock):
            self._lock.close()
            raise RuntimeError(f"Banco em uso por outra instância: {self.caminho}")
        try:
            if self.caminho.exists():
                with open(self.caminho, encoding="utf-8") as f:
                    self._db = de_dict(json.load(f))
            else:
                self._db = Database()
        except BaseException:
            self.fechar()
            raise

    def ler(self, consulta: Callable[[Database], T]) -> T:
        with self._mutex:
            return copy.deepcopy(consulta(self._db))

    def escrever(self, operacao: Callable[[Database], T]) -> T:
        with self._mutex:
            snapshot = copy.deepcopy(self._db)
            try:
                resultado = operacao(self._db)
                self._gravar()
            except BaseException:
                self._db = snapshot
                raise
            return copy.deepcopy(resultado)

    def _gravar(self) -> None:
        conteudo = json.dumps(para_dict(self._db), ensure_ascii=False, indent=2)
        with open(self._tmp, "w", encoding="utf-8") as f:
            f.write(conteudo)
            f.flush()
            os.fsync(f.fileno())
        os.replace(self._tmp, self.caminho)

    def fechar(self) -> None:
        if not self._lock.closed:
            self._lock.close()

    def __enter__(self) -> JsonStore:
        return self

    def __exit__(self, *exc) -> None:
        self.fechar()
