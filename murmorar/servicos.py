"""Casos de uso. Toda alteração passa por JsonStore.escrever (transação atômica)."""
from __future__ import annotations

from dataclasses import dataclass
from datetime import date
from decimal import Decimal
from typing import Optional, TypeVar

from murmorar import validacao
from murmorar.banco import Database, JsonStore
from murmorar.modelo import (Competencia, Contrato, Fatura, Imovel, IndiceReajuste, Inquilino, Pessoa, Proprietario,
                             Recebimento, RegraNegocioError)

P = TypeVar("P", bound=Pessoa)


def _indice_por_id(lista: list, id_: int, entidade: str) -> int:
    for i, item in enumerate(lista):
        if item.id == id_:
            return i
    raise RegraNegocioError(f"{entidade} não encontrado: {id_}")


def _por_id(lista: list, id_: int):
    return next((x for x in lista if x.id == id_), None)


# ======================= Pessoas =======================

class CadastroPessoas:
    """CPF/RG únicos por papel: a mesma pessoa pode ser proprietária de um imóvel e inquilina de outro."""

    def __init__(self, store: JsonStore) -> None:
        self.store = store

    # ----- proprietários -----

    def cadastrar_proprietario(self, p: Proprietario) -> Proprietario:
        def op(db: Database) -> Proprietario:
            self._validar_proprietario(p)
            self._validar_cpf_rg_unicos(db.proprietarios, p)
            p.id = db.proximo_id("pessoa")
            db.proprietarios.append(p)
            return p
        return self.store.escrever(op)

    def atualizar_proprietario(self, id_: int, dados: Proprietario) -> Proprietario:
        def op(db: Database) -> Proprietario:
            idx = _indice_por_id(db.proprietarios, id_, "Proprietário")
            dados.id = id_
            self._validar_proprietario(dados)
            self._validar_cpf_rg_unicos(db.proprietarios, dados)
            db.proprietarios[idx] = dados
            return dados
        return self.store.escrever(op)

    def remover_proprietario(self, id_: int) -> None:
        def op(db: Database) -> None:
            idx = _indice_por_id(db.proprietarios, id_, "Proprietário")
            if any(i.proprietario_id == id_ for i in db.imoveis):
                raise RegraNegocioError("Proprietário possui imóveis cadastrados")
            del db.proprietarios[idx]
        self.store.escrever(op)

    def listar_proprietarios(self) -> list[Proprietario]:
        return self.store.ler(lambda db: db.proprietarios)

    def buscar_proprietario(self, id_: int) -> Optional[Proprietario]:
        return self.store.ler(lambda db: _por_id(db.proprietarios, id_))

    def buscar_proprietario_por_cpf(self, cpf: str) -> Optional[Proprietario]:
        n = validacao.cpf(cpf)
        return self.store.ler(lambda db: next((p for p in db.proprietarios if p.cpf == n), None))

    # ----- inquilinos -----

    def cadastrar_inquilino(self, i: Inquilino) -> Inquilino:
        def op(db: Database) -> Inquilino:
            self._validar_pessoa(i)
            self._validar_cpf_rg_unicos(db.inquilinos, i)
            i.id = db.proximo_id("pessoa")
            db.inquilinos.append(i)
            return i
        return self.store.escrever(op)

    def atualizar_inquilino(self, id_: int, dados: Inquilino) -> Inquilino:
        def op(db: Database) -> Inquilino:
            idx = _indice_por_id(db.inquilinos, id_, "Inquilino")
            dados.id = id_
            self._validar_pessoa(dados)
            self._validar_cpf_rg_unicos(db.inquilinos, dados)
            db.inquilinos[idx] = dados
            return dados
        return self.store.escrever(op)

    def remover_inquilino(self, id_: int) -> None:
        def op(db: Database) -> None:
            idx = _indice_por_id(db.inquilinos, id_, "Inquilino")
            if any(c.inquilino_id == id_ for c in db.contratos):
                raise RegraNegocioError("Inquilino possui contratos registrados")
            del db.inquilinos[idx]
        self.store.escrever(op)

    def listar_inquilinos(self) -> list[Inquilino]:
        return self.store.ler(lambda db: db.inquilinos)

    def buscar_inquilino(self, id_: int) -> Optional[Inquilino]:
        return self.store.ler(lambda db: _por_id(db.inquilinos, id_))

    def buscar_inquilino_por_cpf(self, cpf: str) -> Optional[Inquilino]:
        n = validacao.cpf(cpf)
        return self.store.ler(lambda db: next((p for p in db.inquilinos if p.cpf == n), None))

    # ----- regras -----

    @staticmethod
    def _validar_pessoa(p: Pessoa) -> None:
        p.nome = validacao.obrigatorio(p.nome, "Nome")
        p.cpf = validacao.cpf(p.cpf)
        p.rg = validacao.rg(p.rg)
        p.email = validacao.email(p.email)
        if p.data_nascimento is None:
            raise RegraNegocioError("Data de nascimento é obrigatória")
        validacao.maior_de_idade(p.data_nascimento)

    @classmethod
    def _validar_proprietario(cls, p: Proprietario) -> None:
        cls._validar_pessoa(p)
        d = p.dados_bancarios
        if d is None:
            raise RegraNegocioError("Dados bancários são obrigatórios")
        d.banco = validacao.obrigatorio(d.banco, "Banco")
        d.agencia = validacao.obrigatorio(d.agencia, "Agência")
        d.conta = validacao.obrigatorio(d.conta, "Conta")

    @staticmethod
    def _validar_cpf_rg_unicos(existentes: list[P], p: P) -> None:
        for outra in existentes:
            if outra.id == p.id:
                continue
            if outra.cpf == p.cpf:
                raise RegraNegocioError(f"CPF já cadastrado (id {outra.id})")
            if outra.rg == p.rg:
                raise RegraNegocioError(f"RG já cadastrado (id {outra.id})")


# ======================= Imóveis =======================

def _contrato_ativo(db: Database, imovel_id: int, ref: date) -> Optional[Contrato]:
    return next((c for c in db.contratos if c.imovel_id == imovel_id and c.esta_ativo_em(ref)), None)


class ServicoImoveis:
    def __init__(self, store: JsonStore) -> None:
        self.store = store

    def cadastrar(self, imovel: Imovel) -> Imovel:
        def op(db: Database) -> Imovel:
            self._validar(db, imovel)
            imovel.id = db.proximo_id("imovel")
            db.imoveis.append(imovel)
            return imovel
        return self.store.escrever(op)

    def atualizar(self, id_: int, dados: Imovel) -> Imovel:
        def op(db: Database) -> Imovel:
            idx = _indice_por_id(db.imoveis, id_, "Imóvel")
            dados.id = id_
            self._validar(db, dados)
            db.imoveis[idx] = dados
            return dados
        return self.store.escrever(op)

    def remover(self, id_: int) -> None:
        def op(db: Database) -> None:
            idx = _indice_por_id(db.imoveis, id_, "Imóvel")
            if any(c.imovel_id == id_ for c in db.contratos):
                raise RegraNegocioError("Imóvel possui contratos registrados")
            del db.imoveis[idx]
        self.store.escrever(op)

    def listar(self) -> list[Imovel]:
        return self.store.ler(lambda db: db.imoveis)

    def buscar(self, id_: int) -> Optional[Imovel]:
        return self.store.ler(lambda db: _por_id(db.imoveis, id_))

    def listar_disponiveis(self, ref: Optional[date] = None) -> list[Imovel]:
        ref = ref or date.today()
        return self.store.ler(lambda db: [i for i in db.imoveis if _contrato_ativo(db, i.id, ref) is None])

    def listar_alugados(self, ref: Optional[date] = None) -> list[Imovel]:
        ref = ref or date.today()
        return self.store.ler(lambda db: [i for i in db.imoveis if _contrato_ativo(db, i.id, ref) is not None])

    def esta_alugado(self, imovel_id: int, ref: Optional[date] = None) -> bool:
        return self.get_contrato_ativo(imovel_id, ref) is not None

    def get_contrato_ativo(self, imovel_id: int, ref: Optional[date] = None) -> Optional[Contrato]:
        ref = ref or date.today()
        return self.store.ler(lambda db: _contrato_ativo(db, imovel_id, ref))

    @staticmethod
    def _validar(db: Database, i: Imovel) -> None:
        if _por_id(db.proprietarios, i.proprietario_id) is None:
            raise RegraNegocioError(f"Proprietário não encontrado: {i.proprietario_id}")
        e = i.endereco
        e.rua = validacao.obrigatorio(e.rua, "Rua")
        e.numero = validacao.obrigatorio(e.numero, "Número")
        e.bairro = validacao.obrigatorio(e.bairro, "Bairro")
        e.cidade = validacao.obrigatorio(e.cidade, "Cidade")
        e.estado = validacao.uf(e.estado)
        validacao.nao_negativo(i.quartos, "Quartos")
        validacao.nao_negativo(i.banheiros, "Banheiros")
        validacao.nao_negativo(i.vagas_garagem, "Vagas de garagem")
        if not i.area_construida > 0:
            raise RegraNegocioError("Área construída deve ser positiva")
        i.descricao = (i.descricao or "").strip()


# ======================= Contratos =======================

@dataclass
class ResultadoDesocupacao:
    contrato: Contrato
    multa: Decimal
    faturas_canceladas: int
    fatura_recalculada: Optional[Fatura]


def _contrato(db: Database, id_: int) -> Contrato:
    c = _por_id(db.contratos, id_)
    if c is None:
        raise RegraNegocioError(f"Contrato não encontrado: {id_}")
    return c


def _verificar_disponibilidade(db: Database, imovel_id: int, inicio: date, fim: date, ignorar_id: int = 0) -> None:
    for o in db.contratos:
        if o.imovel_id == imovel_id and o.id != ignorar_id and o.sobrepoe(inicio, fim):
            raise RegraNegocioError(
                f"Imóvel indisponível: conflito com o contrato {o.id} "
                f"({o.data_inicio:%d/%m/%Y} a {o.data_fim_efetiva():%d/%m/%Y})")


class ServicoContratos:
    def __init__(self, store: JsonStore) -> None:
        self.store = store

    def registrar(self, c: Contrato) -> Contrato:
        def op(db: Database) -> Contrato:
            imovel = _por_id(db.imoveis, c.imovel_id)
            if imovel is None:
                raise RegraNegocioError(f"Imóvel não encontrado: {c.imovel_id}")
            inquilino = _por_id(db.inquilinos, c.inquilino_id)
            if inquilino is None:
                raise RegraNegocioError(f"Inquilino não encontrado: {c.inquilino_id}")
            if _por_id(db.proprietarios, imovel.proprietario_id).cpf == inquilino.cpf:
                raise RegraNegocioError("Inquilino é o próprio proprietário do imóvel")
            _verificar_disponibilidade(db, c.imovel_id, c.data_inicio, c.data_fim_prevista())
            c.id = db.proximo_id("contrato")
            db.contratos.append(c)
            return c
        return self.store.escrever(op)

    def registrar_desocupacao(self, contrato_id: int, data: date) -> ResultadoDesocupacao:
        def op(db: Database) -> ResultadoDesocupacao:
            c = _contrato(db, contrato_id)
            c.registrar_desocupacao(data)
            # Permanência além do prazo não pode invadir outro contrato do mesmo imóvel.
            _verificar_disponibilidade(db, c.imovel_id, c.data_inicio, data, c.id)

            ultima = Competencia.de_data(data)
            posteriores = [f for f in db.faturas if f.contrato_id == contrato_id and f.competencia > ultima]
            if any(f.esta_paga() for f in posteriores):
                raise RegraNegocioError("Existem faturas pagas com competência posterior à desocupação")
            for f in posteriores:
                db.faturas.remove(f)

            # Fatura do mês da saída já emitida: recalcula (pró-rata + multa).
            recalculada = None
            for idx, f in enumerate(db.faturas):
                if f.contrato_id == contrato_id and f.competencia == ultima:
                    if f.esta_paga():
                        raise RegraNegocioError(f"Fatura de {ultima} já paga; não é possível recalculá-la")
                    recalculada = c.gerar_fatura(f.id, ultima, db.taxa)
                    db.faturas[idx] = recalculada
            return ResultadoDesocupacao(c, c.calcular_multa(), len(posteriores), recalculada)
        return self.store.escrever(op)

    def listar(self) -> list[Contrato]:
        return self.store.ler(lambda db: db.contratos)

    def buscar(self, id_: int) -> Optional[Contrato]:
        return self.store.ler(lambda db: _por_id(db.contratos, id_))

    def get_contratos_do_inquilino(self, inquilino_id: int) -> list[Contrato]:
        return self.store.ler(lambda db: [c for c in db.contratos if c.inquilino_id == inquilino_id])

    def possui_contrato_ativo(self, inquilino_id: int, ref: Optional[date] = None) -> bool:
        ref = ref or date.today()
        return self.store.ler(lambda db: any(c.inquilino_id == inquilino_id and c.esta_ativo_em(ref)
                                             for c in db.contratos))


# ======================= Índices de reajuste =======================

class ServicoIndices:
    """Tabela de índices: % acumulado em 12 meses, por índice e competência."""

    def __init__(self, store: JsonStore) -> None:
        self.store = store

    def registrar(self, indice: IndiceReajuste, comp: Competencia, percentual: Decimal) -> None:
        percentual = Decimal(percentual)
        if not Decimal(-50) <= percentual <= Decimal(100):
            raise RegraNegocioError("Percentual fora da faixa plausível (-50% a 100%)")

        def op(db: Database) -> None:
            db.indices.setdefault(indice.value, {})[comp.iso()] = percentual
        self.store.escrever(op)

    def listar(self) -> dict[str, dict[str, Decimal]]:
        return self.store.ler(lambda db: db.indices)


# ======================= Faturamento =======================

def _possui_fatura(db: Database, contrato_id: int, comp: Competencia) -> bool:
    return any(f.contrato_id == contrato_id and f.competencia == comp for f in db.faturas)


class ServicoFaturamento:
    """Garante a restrição {contrato, competencia} único."""

    def __init__(self, store: JsonStore) -> None:
        self.store = store

    def gerar_faturas(self, comp: Competencia) -> tuple[list[Fatura], list[str]]:
        """Escopo: todos os contratos vigentes. Retorna (geradas, pendências)."""
        def op(db: Database) -> tuple[list[Fatura], list[str]]:
            geradas, pendencias = [], []
            for c in db.contratos:
                if c.esta_vigente(comp) and not _possui_fatura(db, c.id, comp):
                    try:
                        f = c.gerar_fatura(0, comp, db.taxa)
                    except RegraNegocioError as e:
                        pendencias.append(str(e))
                        continue
                    f.id = db.proximo_id("fatura")
                    db.faturas.append(f)
                    geradas.append(f)
            return geradas, pendencias
        return self.store.escrever(op)

    def gerar_fatura(self, comp: Competencia, contrato_id: int) -> Fatura:
        """Escopo: um contrato específico."""
        def op(db: Database) -> Fatura:
            c = _contrato(db, contrato_id)
            if _possui_fatura(db, contrato_id, comp):
                raise RegraNegocioError(f"Já existe fatura do contrato {contrato_id} em {comp}")
            f = c.gerar_fatura(db.proximo_id("fatura"), comp, db.taxa)
            db.faturas.append(f)
            return f
        return self.store.escrever(op)

    def registrar_recebimento(self, fatura_id: int, r: Recebimento) -> Fatura:
        def op(db: Database) -> Fatura:
            f = _por_id(db.faturas, fatura_id)
            if f is None:
                raise RegraNegocioError(f"Fatura não encontrada: {fatura_id}")
            f.registrar_recebimento(r)
            return f
        return self.store.escrever(op)

    def possui_fatura(self, contrato_id: int, comp: Competencia) -> bool:
        return self.store.ler(lambda db: _possui_fatura(db, contrato_id, comp))

    def buscar(self, id_: int) -> Optional[Fatura]:
        return self.store.ler(lambda db: _por_id(db.faturas, id_))

    def listar(self, contrato_id: Optional[int] = None, comp: Optional[Competencia] = None,
               somente_em_aberto: bool = False) -> list[Fatura]:
        return self.store.ler(lambda db: sorted(
            (f for f in db.faturas
             if (contrato_id is None or f.contrato_id == contrato_id)
             and (comp is None or f.competencia == comp)
             and not (somente_em_aberto and f.esta_paga())),
            key=lambda f: (f.competencia, f.contrato_id)))
