"""Interface de console."""
from __future__ import annotations

import sys
from datetime import date, datetime
from decimal import Decimal, InvalidOperation
from enum import Enum
from typing import Callable, Optional, TypeVar

from murmorar.banco import JsonStore
from murmorar.modelo import (Competencia, Contrato, DadosBancarios, Endereco, Fatura, FormaPagamento, Imovel,
                             IndiceReajuste, Inquilino, Padrao, Pessoa, Proprietario, Recebimento, RegraNegocioError,
                             TipoConta, TipoImovel, TipoMulta)
from murmorar.servicos import (CadastroPessoas, ServicoContratos, ServicoFaturamento, ServicoImoveis,
                               ServicoIndices)

E = TypeVar("E", bound=Enum)


class FimDaEntrada(Exception):
    pass


# ---------------- formatação ----------------

def moeda(v: Decimal) -> str:
    s = f"{v:,.2f}".replace(",", "X").replace(".", ",").replace("X", ".")
    return f"R$ {s}"


def fdata(d: Optional[date]) -> str:
    return d.strftime("%d/%m/%Y") if d else "-"


def fcpf(c: str) -> str:
    return f"{c[:3]}.{c[3:6]}.{c[6:9]}-{c[9:]}"


# ---------------- entrada ----------------

class Entrada:
    """Leitura validada. Enter vazio mantém o valor atual (quando houver)."""

    def __init__(self, ler: Callable[[str], str] = input) -> None:
        self._ler = ler

    def _linha(self, rotulo: str, atual: object = None) -> str:
        prompt = f"{rotulo} [{atual}]: " if atual not in (None, "") else f"{rotulo}: "
        try:
            return self._ler(prompt).strip()
        except EOFError:
            raise FimDaEntrada from None

    def texto(self, rotulo: str, atual: Optional[str] = None, obrigatorio: bool = True) -> Optional[str]:
        while True:
            v = self._linha(rotulo, atual)
            if v:
                return v
            if atual or not obrigatorio:
                return atual
            print("  Campo obrigatório.")

    def inteiro(self, rotulo: str, atual: Optional[int] = None) -> int:
        while True:
            v = self._linha(rotulo, atual)
            if not v and atual is not None:
                return atual
            try:
                return int(v)
            except ValueError:
                print("  Número inteiro inválido.")

    def decimal(self, rotulo: str, atual: Optional[Decimal] = None) -> Decimal:
        while True:
            v = self._linha(rotulo, atual)
            if not v and atual is not None:
                return atual
            try:
                return Decimal(v.replace(".", "").replace(",", ".") if "," in v else v)
            except InvalidOperation:
                print("  Valor inválido (ex.: 1500,00).")

    def data(self, rotulo: str, atual: Optional[date] = None) -> date:
        while True:
            v = self._linha(f"{rotulo} (dd/mm/aaaa)", fdata(atual) if atual else None)
            if not v and atual is not None:
                return atual
            try:
                return datetime.strptime(v, "%d/%m/%Y").date()
            except ValueError:
                print("  Data inválida.")

    def competencia(self, rotulo: str, atual: Optional[Competencia] = None) -> Competencia:
        while True:
            v = self._linha(f"{rotulo} (mm/aaaa)", atual)
            if not v and atual is not None:
                return atual
            try:
                return Competencia.parse(v)
            except ValueError:
                print("  Competência inválida.")

    def opcao(self, rotulo: str, tipo: type[E], atual: Optional[E] = None) -> E:
        valores = list(tipo)
        legenda = ", ".join(f"{i}={v.value}" for i, v in enumerate(valores, 1))
        while True:
            v = self._linha(f"{rotulo} ({legenda})", atual.value if atual else None)
            if not v and atual is not None:
                return atual
            if v.isdigit() and 1 <= int(v) <= len(valores):
                return valores[int(v) - 1]
            for x in valores:
                if x.value == v.upper():
                    return x
            print("  Opção inválida.")

    def confirmar(self, rotulo: str) -> bool:
        return self._linha(f"{rotulo} (s/N)").lower() == "s"


# ---------------- aplicação ----------------

class ConsoleApp:
    def __init__(self, store: JsonStore, entrada: Optional[Entrada] = None) -> None:
        self.pessoas = CadastroPessoas(store)
        self.imoveis = ServicoImoveis(store)
        self.contratos = ServicoContratos(store)
        self.indices = ServicoIndices(store)
        self.faturamento = ServicoFaturamento(store)
        self.e = entrada or Entrada()

    def executar(self) -> None:
        try:
            self._menu("MürMorar", [
                ("Proprietários", self.menu_proprietarios),
                ("Inquilinos", self.menu_inquilinos),
                ("Imóveis", self.menu_imoveis),
                ("Contratos", self.menu_contratos),
                ("Faturas", self.menu_faturas),
                ("Índices de reajuste", self.menu_indices),
            ])
        except (FimDaEntrada, KeyboardInterrupt):
            print()

    def _menu(self, titulo: str, opcoes: list[tuple[str, Callable[[], None]]]) -> None:
        while True:
            print(f"\n== {titulo} ==")
            for i, (nome, _) in enumerate(opcoes, 1):
                print(f"{i}) {nome}")
            print("0) Voltar/Sair")
            op = self.e.inteiro("Opção")
            if op == 0:
                return
            if not 1 <= op <= len(opcoes):
                print("Opção inválida.")
                continue
            try:
                opcoes[op - 1][1]()
            except RegraNegocioError as ex:
                print(f"ERRO: {ex}")

    @staticmethod
    def _existe(obj, entidade: str, id_: int):
        if obj is None:
            raise RegraNegocioError(f"{entidade} não encontrado: {id_}")
        return obj

    # ----- proprietários -----

    def menu_proprietarios(self) -> None:
        def listar():
            for p in self.pessoas.listar_proprietarios():
                print(f"{resumo_pessoa(p)} | {p.dados_bancarios}")

        def editar():
            id_ = self.e.inteiro("Id")
            atual = self._existe(self.pessoas.buscar_proprietario(id_), "Proprietário", id_)
            print("Atualizado:", resumo_pessoa(self.pessoas.atualizar_proprietario(id_, self._form_proprietario(atual))))

        def remover():
            id_ = self.e.inteiro("Id")
            if self.e.confirmar(f"Remover proprietário {id_}?"):
                self.pessoas.remover_proprietario(id_)
                print("Removido.")

        def buscar():
            p = self.pessoas.buscar_proprietario_por_cpf(self.e.texto("CPF"))
            print(resumo_pessoa(p) if p else "Não encontrado.")

        self._menu("Proprietários", [
            ("Listar", listar),
            ("Cadastrar", lambda: print("Cadastrado:", resumo_pessoa(
                self.pessoas.cadastrar_proprietario(self._form_proprietario())))),
            ("Editar", editar), ("Remover", remover), ("Buscar por CPF", buscar)])

    def _form_proprietario(self, a: Optional[Proprietario] = None) -> Proprietario:
        dados = self._form_pessoa(a)
        b = a.dados_bancarios if a else None
        banco = DadosBancarios(
            banco=self.e.texto("Banco", b and b.banco),
            agencia=self.e.texto("Agência", b and b.agencia),
            conta=self.e.texto("Conta", b and b.conta),
            tipo_conta=self.e.opcao("Tipo de conta", TipoConta, b and b.tipo_conta))
        return Proprietario(**dados, dados_bancarios=banco)

    # ----- inquilinos -----

    def menu_inquilinos(self) -> None:
        def listar():
            for i in self.pessoas.listar_inquilinos():
                ativo = " | contrato ativo" if self.contratos.possui_contrato_ativo(i.id) else ""
                print(resumo_pessoa(i) + ativo)

        def editar():
            id_ = self.e.inteiro("Id")
            atual = self._existe(self.pessoas.buscar_inquilino(id_), "Inquilino", id_)
            print("Atualizado:", resumo_pessoa(
                self.pessoas.atualizar_inquilino(id_, Inquilino(**self._form_pessoa(atual)))))

        def remover():
            id_ = self.e.inteiro("Id")
            if self.e.confirmar(f"Remover inquilino {id_}?"):
                self.pessoas.remover_inquilino(id_)
                print("Removido.")

        def buscar():
            p = self.pessoas.buscar_inquilino_por_cpf(self.e.texto("CPF"))
            print(resumo_pessoa(p) if p else "Não encontrado.")

        def contratos():
            for c in self.contratos.get_contratos_do_inquilino(self.e.inteiro("Id do inquilino")):
                print(resumo_contrato(c))

        self._menu("Inquilinos", [
            ("Listar", listar),
            ("Cadastrar", lambda: print("Cadastrado:", resumo_pessoa(
                self.pessoas.cadastrar_inquilino(Inquilino(**self._form_pessoa()))))),
            ("Editar", editar), ("Remover", remover), ("Buscar por CPF", buscar),
            ("Contratos do inquilino", contratos)])

    def _form_pessoa(self, a: Optional[Pessoa] = None) -> dict:
        nome = self.e.texto("Nome", a and a.nome)
        cpf = self.e.texto("CPF", a and a.cpf)
        rg = self.e.texto("RG", a and a.rg)
        nasc = self.e.data("Nascimento", a and a.data_nascimento)
        email = self.e.texto("E-mail (opcional)", a and a.email, obrigatorio=False)
        tels = self.e.texto("Telefones separados por ';' (opcional)",
                            ";".join(a.telefones) if a else None, obrigatorio=False)
        return dict(nome=nome, cpf=cpf, rg=rg, data_nascimento=nasc, email=email,
                    telefones=[t.strip() for t in (tels or "").split(";") if t.strip()])

    # ----- imóveis -----

    def menu_imoveis(self) -> None:
        def editar():
            id_ = self.e.inteiro("Id")
            atual = self._existe(self.imoveis.buscar(id_), "Imóvel", id_)
            print("Atualizado:", resumo_imovel(self.imoveis.atualizar(id_, self._form_imovel(atual))))

        def remover():
            id_ = self.e.inteiro("Id")
            if self.e.confirmar(f"Remover imóvel {id_}?"):
                self.imoveis.remover(id_)
                print("Removido.")

        def alugados():
            for i in self.imoveis.listar_alugados():
                print(f"{resumo_imovel(i)} | contrato #{self.imoveis.get_contrato_ativo(i.id).id}")

        self._menu("Imóveis", [
            ("Listar todos", lambda: [print(resumo_imovel(i)) for i in self.imoveis.listar()]),
            ("Listar disponíveis", lambda: [print(resumo_imovel(i)) for i in self.imoveis.listar_disponiveis()]),
            ("Listar alugados", alugados),
            ("Cadastrar", lambda: print("Cadastrado:", resumo_imovel(self.imoveis.cadastrar(self._form_imovel())))),
            ("Editar", editar), ("Remover", remover)])

    def _form_imovel(self, a: Optional[Imovel] = None) -> Imovel:
        en = a.endereco if a else None
        proprietario_id = self.e.inteiro("Id do proprietário", a and a.proprietario_id)
        endereco = Endereco(rua=self.e.texto("Rua", en and en.rua), numero=self.e.texto("Número", en and en.numero),
                            bairro=self.e.texto("Bairro", en and en.bairro),
                            cidade=self.e.texto("Cidade", en and en.cidade), estado=self.e.texto("UF", en and en.estado))
        return Imovel(
            endereco=endereco,
            quartos=self.e.inteiro("Quartos", a and a.quartos),
            banheiros=self.e.inteiro("Banheiros", a and a.banheiros),
            vagas_garagem=self.e.inteiro("Vagas de garagem", a and a.vagas_garagem),
            andar=self.e.inteiro("Andar", a and a.andar),
            padrao=self.e.opcao("Padrão", Padrao, a and a.padrao),
            tipo=self.e.opcao("Tipo", TipoImovel, a and a.tipo),
            area_construida=float(self.e.decimal("Área construída (m²)",
                                                  Decimal(str(a.area_construida)) if a else None)),
            descricao=self.e.texto("Descrição (opcional)", a and a.descricao, obrigatorio=False) or "",
            proprietario_id=proprietario_id)

    # ----- contratos -----

    def menu_contratos(self) -> None:
        def detalhar():
            id_ = self.e.inteiro("Id")
            c = self._existe(self.contratos.buscar(id_), "Contrato", id_)
            print(resumo_contrato(c))
            multa = f"{c.valor_multa}%" if c.tipo_multa is TipoMulta.PERCENTUAL else moeda(c.valor_multa)
            print(f"  Reajuste: {c.indice_reajuste.value} | Multa: {c.tipo_multa.value} {multa} "
                  f"| Vencimento: dia {c.dia_vencimento} do mês seguinte")
            for f in self.faturamento.listar(contrato_id=id_):
                print("  " + resumo_fatura(f))

        def registrar():
            c = Contrato(
                imovel_id=self.e.inteiro("Id do imóvel"),
                inquilino_id=self.e.inteiro("Id do inquilino"),
                valor_mensal=self.e.decimal("Valor mensal"),
                data_inicio=self.e.data("Data de início"),
                duracao_meses=self.e.inteiro("Duração (meses)"),
                indice_reajuste=self.e.opcao("Índice de reajuste", IndiceReajuste),
                tipo_multa=self.e.opcao("Tipo de multa", TipoMulta),
                valor_multa=self.e.decimal("Valor da multa (R$ ou %)"),
                dia_vencimento=self.e.inteiro("Dia de vencimento (1-28)", 10))
            print("Registrado:", resumo_contrato(self.contratos.registrar(c)))

        def desocupar():
            id_ = self.e.inteiro("Id do contrato")
            r = self.contratos.registrar_desocupacao(id_, self.e.data("Data de desocupação", date.today()))
            print("Desocupação registrada.")
            if r.contrato.saiu_antes_do_prazo():
                print(f"Saída antes do prazo. Multa rescisória: {moeda(r.multa)} (cobrada na fatura do mês da saída)")
            if r.faturas_canceladas:
                print(f"Faturas em aberto posteriores removidas: {r.faturas_canceladas}")
            if r.fatura_recalculada:
                print("Fatura recalculada:", resumo_fatura(r.fatura_recalculada))

        self._menu("Contratos", [
            ("Listar", lambda: [print(resumo_contrato(c)) for c in self.contratos.listar()]),
            ("Detalhar (com faturas)", detalhar),
            ("Registrar contrato", registrar),
            ("Registrar desocupação", desocupar)])

    # ----- faturas -----

    def menu_faturas(self) -> None:
        def gerar():
            comp = self.e.competencia("Competência", Competencia.atual())
            if self.e.confirmar("Gerar para todos os contratos vigentes?"):
                geradas, pendencias = self.faturamento.gerar_faturas(comp)
                for f in geradas:
                    print(resumo_fatura(f))
                print(f"{len(geradas)} fatura(s) gerada(s).")
                for p in pendencias:
                    print("PENDENTE:", p)
            else:
                print(resumo_fatura(self.faturamento.gerar_fatura(comp, self.e.inteiro("Id do contrato"))))

        def receber():
            id_ = self.e.inteiro("Id da fatura")
            f = self._existe(self.faturamento.buscar(id_), "Fatura", id_)
            print(resumo_fatura(f))
            r = Recebimento(data_pagamento=self.e.data("Data do pagamento", date.today()),
                            valor_pago=self.e.decimal("Valor pago", f.valor_total),
                            forma_pagamento=self.e.opcao("Forma de pagamento", FormaPagamento))
            print("Quitada:", resumo_fatura(self.faturamento.registrar_recebimento(id_, r)))

        def listar():
            contrato = self.e.texto("Id do contrato (vazio = todos)", obrigatorio=False)
            comp = self.e.texto("Competência mm/aaaa (vazio = todas)", obrigatorio=False)
            try:
                contrato_id = int(contrato) if contrato else None
                competencia = Competencia.parse(comp) if comp else None
            except ValueError:
                raise RegraNegocioError("Filtro inválido") from None
            for f in self.faturamento.listar(contrato_id, competencia):
                print(resumo_fatura(f))

        self._menu("Faturas", [
            ("Gerar faturas", gerar),
            ("Registrar recebimento", receber),
            ("Listar faturas", listar),
            ("Listar em aberto", lambda: [print(resumo_fatura(f))
                                          for f in self.faturamento.listar(somente_em_aberto=True)])])

    # ----- índices -----

    def menu_indices(self) -> None:
        def registrar():
            indice = self.e.opcao("Índice", IndiceReajuste)
            comp = self.e.competencia("Competência")
            pct = self.e.decimal("% acumulado em 12 meses (ex.: 4,5)")
            self.indices.registrar(indice, comp, pct)
            print("Registrado.")

        def listar():
            for indice, tabela in sorted(self.indices.listar().items()):
                for comp, pct in tabela.items():
                    print(f"{indice} {Competencia.parse(comp)}: {pct}%")

        self._menu("Índices de reajuste", [("Registrar", registrar), ("Listar", listar)])


# ---------------- resumos ----------------

def resumo_pessoa(p: Pessoa) -> str:
    tel = f" | tel {', '.join(p.telefones)}" if p.telefones else ""
    return f"#{p.id} {p.nome} | CPF {fcpf(p.cpf)} | RG {p.rg}{tel}"


def resumo_imovel(i: Imovel) -> str:
    return (f"#{i.id} {i.tipo.value}/{i.padrao.value} | {i.endereco} | {i.quartos}q {i.banheiros}b "
            f"{i.vagas_garagem}v | {i.area_construida} m² | proprietário #{i.proprietario_id}")


def resumo_contrato(c: Contrato) -> str:
    saida = f" | desocupado em {fdata(c.data_desocupacao)}" if c.data_desocupacao else ""
    return (f"#{c.id} imóvel #{c.imovel_id} | inquilino #{c.inquilino_id} | {moeda(c.valor_mensal)}/mês | "
            f"{fdata(c.data_inicio)} a {fdata(c.data_fim_prevista())}{saida}")


def resumo_fatura(f: Fatura) -> str:
    multa = f" (aluguel {moeda(f.valor_aluguel)} + multa {moeda(f.valor_multa)})" if f.valor_multa else ""
    situacao = (f"PAGA em {fdata(f.recebimento.data_pagamento)} ({f.recebimento.forma_pagamento.value})"
                if f.recebimento else "EM ABERTO")
    return (f"#{f.id} contrato #{f.contrato_id} | {f.competencia} | venc. {fdata(f.data_vencimento)} | "
            f"{moeda(f.valor_total)}{multa} | {situacao}")


def main(argv: list[str]) -> int:
    caminho = argv[0] if argv else "data/murmorar.json"
    try:
        with JsonStore(caminho) as store:
            print(f"Banco: {store.caminho}")
            ConsoleApp(store).executar()
    except (RuntimeError, OSError, ValueError) as ex:
        print(f"Falha: {ex}", file=sys.stderr)
        return 1
    return 0
