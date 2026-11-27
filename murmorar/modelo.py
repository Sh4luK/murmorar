"""Entidades do diagrama de classes e regras de negócio puras."""
from __future__ import annotations

import calendar
import re
from dataclasses import dataclass, field
from datetime import date, timedelta
from decimal import ROUND_HALF_UP, Decimal
from enum import Enum
from typing import Callable, Optional


class RegraNegocioError(Exception):
    pass


class TipoConta(Enum):
    CORRENTE = "CORRENTE"
    POUPANCA = "POUPANCA"


class Padrao(Enum):
    ALTO = "ALTO"
    MEDIO = "MEDIO"
    BAIXO = "BAIXO"


class TipoImovel(Enum):
    RESIDENCIAL = "RESIDENCIAL"
    COMERCIAL = "COMERCIAL"
    INDUSTRIAL = "INDUSTRIAL"


class IndiceReajuste(Enum):
    IGPM = "IGPM"
    IPCA = "IPCA"
    INPC = "INPC"


class TipoMulta(Enum):
    VALOR_FIXO = "VALOR_FIXO"
    PERCENTUAL = "PERCENTUAL"


class FormaPagamento(Enum):
    PIX = "PIX"
    BOLETO = "BOLETO"
    TRANSFERENCIA = "TRANSFERENCIA"
    DINHEIRO = "DINHEIRO"


ZERO = Decimal("0.00")
CEM = Decimal(100)


def arredondar(valor: Decimal) -> Decimal:
    return valor.quantize(Decimal("0.01"), rounding=ROUND_HALF_UP)


def somar_meses(d: date, meses: int) -> date:
    """Soma meses limitando o dia ao fim do mês (31/01 + 1 mês = 28/02)."""
    total = d.year * 12 + d.month - 1 + meses
    ano, mes = divmod(total, 12)
    mes += 1
    return date(ano, mes, min(d.day, calendar.monthrange(ano, mes)[1]))


@dataclass(frozen=True, order=True)
class Competencia:
    """Mês/ano de referência (equivalente ao YearMonth do diagrama)."""

    ano: int
    mes: int

    def __post_init__(self) -> None:
        if not 1 <= self.mes <= 12 or not 1900 <= self.ano <= 9999:
            raise ValueError(f"Competência inválida: {self.mes}/{self.ano}")

    @staticmethod
    def de_data(d: date) -> Competencia:
        return Competencia(d.year, d.month)

    @staticmethod
    def atual() -> Competencia:
        return Competencia.de_data(date.today())

    @staticmethod
    def parse(texto: str) -> Competencia:
        """Aceita 'MM/AAAA' ou 'AAAA-MM'."""
        t = texto.strip()
        m = re.fullmatch(r"(\d{1,2})/(\d{4})", t)
        if m:
            return Competencia(int(m.group(2)), int(m.group(1)))
        m = re.fullmatch(r"(\d{4})-(\d{2})", t)
        if m:
            return Competencia(int(m.group(1)), int(m.group(2)))
        raise ValueError(f"Competência inválida: {texto}")

    def somar(self, meses: int) -> Competencia:
        total = self.ano * 12 + self.mes - 1 + meses
        return Competencia(total // 12, total % 12 + 1)

    def meses_ate(self, outra: Competencia) -> int:
        return (outra.ano - self.ano) * 12 + (outra.mes - self.mes)

    @property
    def dias(self) -> int:
        return calendar.monthrange(self.ano, self.mes)[1]

    @property
    def primeiro_dia(self) -> date:
        return date(self.ano, self.mes, 1)

    @property
    def ultimo_dia(self) -> date:
        return date(self.ano, self.mes, self.dias)

    def iso(self) -> str:
        return f"{self.ano:04d}-{self.mes:02d}"

    def __str__(self) -> str:
        return f"{self.mes:02d}/{self.ano}"


@dataclass(kw_only=True)
class Endereco:
    rua: str
    numero: str
    bairro: str
    cidade: str
    estado: str

    def __str__(self) -> str:
        return f"{self.rua}, {self.numero} - {self.bairro}, {self.cidade}/{self.estado}"


@dataclass(kw_only=True)
class DadosBancarios:
    banco: str
    agencia: str
    conta: str
    tipo_conta: TipoConta

    def __str__(self) -> str:
        return f"{self.banco} ag. {self.agencia} conta {self.conta} ({self.tipo_conta.value})"


def normalizar_telefone(tel: str) -> str:
    digitos = re.sub(r"\D", "", tel or "")
    if len(digitos) not in (10, 11):
        raise RegraNegocioError(f"Telefone inválido (use DDD + número): {tel}")
    return digitos


@dataclass(kw_only=True)
class Pessoa:
    """Classe abstrata do diagrama: use Proprietario ou Inquilino."""

    id: int = 0
    nome: str
    cpf: str
    rg: str
    data_nascimento: date
    email: Optional[str] = None
    telefones: list[str] = field(default_factory=list)

    def __post_init__(self) -> None:
        if type(self) is Pessoa:
            raise TypeError("Pessoa é abstrata")
        self.telefones = list(dict.fromkeys(normalizar_telefone(t) for t in self.telefones))

    def adicionar_telefone(self, tel: str) -> None:
        n = normalizar_telefone(tel)
        if n not in self.telefones:
            self.telefones.append(n)

    def remover_telefone(self, tel: str) -> None:
        n = normalizar_telefone(tel)
        if n not in self.telefones:
            raise RegraNegocioError(f"Telefone não cadastrado: {tel}")
        self.telefones.remove(n)


@dataclass(kw_only=True)
class Proprietario(Pessoa):
    dados_bancarios: DadosBancarios


@dataclass(kw_only=True)
class Inquilino(Pessoa):
    pass


@dataclass(kw_only=True)
class Imovel:
    id: int = 0
    endereco: Endereco
    quartos: int
    banheiros: int
    vagas_garagem: int
    andar: int
    padrao: Padrao
    tipo: TipoImovel
    area_construida: float
    descricao: str = ""
    proprietario_id: int


@dataclass(kw_only=True)
class Recebimento:
    data_pagamento: date
    valor_pago: Decimal
    forma_pagamento: FormaPagamento

    def __post_init__(self) -> None:
        self.valor_pago = arredondar(Decimal(self.valor_pago))
        if self.valor_pago <= 0:
            raise RegraNegocioError("Valor pago deve ser positivo")


@dataclass(kw_only=True)
class Fatura:
    id: int = 0
    contrato_id: int
    competencia: Competencia
    data_vencimento: date
    valor_aluguel: Decimal
    valor_multa: Decimal = ZERO
    recebimento: Optional[Recebimento] = None

    @property
    def valor_total(self) -> Decimal:
        return self.valor_aluguel + self.valor_multa

    def esta_paga(self) -> bool:
        return self.recebimento is not None

    def registrar_recebimento(self, r: Recebimento, hoje: Optional[date] = None) -> None:
        if self.esta_paga():
            raise RegraNegocioError(f"Fatura {self.id} já está paga")
        if r.data_pagamento > (hoje or date.today()):
            raise RegraNegocioError("Data de pagamento no futuro")
        if r.valor_pago < self.valor_total:
            raise RegraNegocioError(f"Valor pago inferior ao total da fatura ({self.valor_total})")
        self.recebimento = r


# Consulta de índice: (índice, competência) -> % acumulado em 12 meses, ou None se não cadastrado.
ConsultaIndice = Callable[[IndiceReajuste, Competencia], Optional[Decimal]]


@dataclass(kw_only=True)
class Contrato:
    id: int = 0
    imovel_id: int
    inquilino_id: int
    valor_mensal: Decimal
    data_inicio: date
    duracao_meses: int
    indice_reajuste: IndiceReajuste
    tipo_multa: TipoMulta
    valor_multa: Decimal
    dia_vencimento: int = 10
    data_desocupacao: Optional[date] = None

    def __post_init__(self) -> None:
        self.valor_mensal = arredondar(Decimal(self.valor_mensal))
        self.valor_multa = Decimal(self.valor_multa)
        if self.valor_mensal <= 0:
            raise RegraNegocioError("Valor mensal deve ser positivo")
        if self.duracao_meses <= 0:
            raise RegraNegocioError("Duração deve ser de pelo menos 1 mês")
        if self.valor_multa < 0:
            raise RegraNegocioError("Valor da multa não pode ser negativo")
        if self.tipo_multa is TipoMulta.PERCENTUAL and self.valor_multa > CEM:
            raise RegraNegocioError("Multa percentual não pode exceder 100%")
        if not 1 <= self.dia_vencimento <= 28:
            raise RegraNegocioError("Dia de vencimento deve estar entre 1 e 28")

    # ----- prazos -----

    def data_fim_prevista(self) -> date:
        return somar_meses(self.data_inicio, self.duracao_meses) - timedelta(days=1)

    def data_fim_efetiva(self) -> date:
        return self.data_desocupacao or self.data_fim_prevista()

    def esta_vigente(self, ref: Competencia) -> bool:
        return Competencia.de_data(self.data_inicio) <= ref <= Competencia.de_data(self.data_fim_efetiva())

    def esta_ativo_em(self, d: date) -> bool:
        return self.data_inicio <= d <= self.data_fim_efetiva()

    def sobrepoe(self, inicio: date, fim: date) -> bool:
        return inicio <= self.data_fim_efetiva() and fim >= self.data_inicio

    # ----- desocupação e multa -----

    def registrar_desocupacao(self, data: date) -> None:
        if self.data_desocupacao is not None:
            raise RegraNegocioError(f"Desocupação já registrada em {self.data_desocupacao:%d/%m/%Y}")
        if data < self.data_inicio:
            raise RegraNegocioError("Desocupação anterior ao início do contrato")
        self.data_desocupacao = data

    def saiu_antes_do_prazo(self) -> bool:
        return self.data_desocupacao is not None and self.data_desocupacao < self.data_fim_prevista()

    def calcular_multa(self) -> Decimal:
        """Multa proporcional ao período restante (Lei 8.245/91, art. 4º).

        VALOR_FIXO: valor_multa x dias restantes / dias totais.
        PERCENTUAL: valor_multa % do valor total do contrato x dias restantes / dias totais.
        """
        if not self.saiu_antes_do_prazo():
            return ZERO
        fim = self.data_fim_prevista()
        dias_totais = (fim - self.data_inicio).days + 1
        dias_restantes = (fim - self.data_desocupacao).days
        if self.tipo_multa is TipoMulta.VALOR_FIXO:
            base = self.valor_multa
        else:
            base = self.valor_mensal * self.duracao_meses * self.valor_multa / CEM
        return arredondar(base * dias_restantes / dias_totais)

    # ----- faturamento -----

    def valor_reajustado(self, comp: Competencia, consultar: ConsultaIndice) -> Decimal:
        """Reajuste anual: a cada 12 meses aplica o índice acumulado do mês anterior ao aniversário."""
        inicio = Competencia.de_data(self.data_inicio)
        valor = self.valor_mensal
        for ano in range(1, inicio.meses_ate(comp) // 12 + 1):
            ref = inicio.somar(12 * ano - 1)
            taxa = consultar(self.indice_reajuste, ref)
            if taxa is None:
                raise RegraNegocioError(
                    f"Cadastre o {self.indice_reajuste.value} acumulado de {ref} para reajustar o contrato {self.id}")
            valor = arredondar(valor * (1 + taxa / CEM))
        return valor

    def dias_ocupados(self, comp: Competencia) -> int:
        inicio = max(self.data_inicio, comp.primeiro_dia)
        fim = min(self.data_fim_efetiva(), comp.ultimo_dia)
        return max(0, (fim - inicio).days + 1)

    def gerar_fatura(self, fatura_id: int, comp: Competencia, consultar: ConsultaIndice) -> Fatura:
        """Aluguel do mês (pró-rata em mês incompleto) + multa no mês da saída antecipada.
        Vencimento no mês seguinte à competência (aluguel pago vencido, Lei 8.245/91, art. 42)."""
        if not self.esta_vigente(comp):
            raise RegraNegocioError(f"Contrato {self.id} não está vigente em {comp}")
        mensal = self.valor_reajustado(comp, consultar)
        dias = self.dias_ocupados(comp)
        aluguel = mensal if dias == comp.dias else arredondar(mensal * dias / comp.dias)
        multa = ZERO
        if self.saiu_antes_do_prazo() and comp == Competencia.de_data(self.data_desocupacao):
            multa = self.calcular_multa()
        venc = comp.somar(1)
        return Fatura(id=fatura_id, contrato_id=self.id, competencia=comp,
                      data_vencimento=date(venc.ano, venc.mes, self.dia_vencimento),
                      valor_aluguel=aluguel, valor_multa=multa)
