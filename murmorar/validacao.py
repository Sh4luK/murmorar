from __future__ import annotations

import re
from datetime import date
from typing import Optional

from murmorar.modelo import RegraNegocioError

UFS = {"AC", "AL", "AP", "AM", "BA", "CE", "DF", "ES", "GO", "MA", "MT", "MS", "MG", "PA", "PB", "PR",
       "PE", "PI", "RJ", "RN", "RS", "RO", "RR", "SC", "SP", "SE", "TO"}


def obrigatorio(valor: Optional[str], campo: str) -> str:
    if valor is None or not valor.strip():
        raise RegraNegocioError(f"{campo} é obrigatório")
    return valor.strip()


def cpf(valor: str) -> str:
    """Retorna só os dígitos, validando os dígitos verificadores."""
    d = re.sub(r"\D", "", valor or "")
    if len(d) != 11 or len(set(d)) == 1:
        raise RegraNegocioError(f"CPF inválido: {valor}")
    for pos in (9, 10):
        soma = sum(int(d[i]) * (pos + 1 - i) for i in range(pos))
        if (soma * 10) % 11 % 10 != int(d[pos]):
            raise RegraNegocioError(f"CPF inválido: {valor}")
    return d


def rg(valor: str) -> str:
    """RG não tem formato nacional único: normaliza para alfanumérico maiúsculo."""
    n = re.sub(r"[^0-9A-Za-z]", "", valor or "").upper()
    if not 5 <= len(n) <= 14:
        raise RegraNegocioError(f"RG inválido: {valor}")
    return n


def email(valor: Optional[str]) -> Optional[str]:
    if not valor or not valor.strip():
        return None
    e = valor.strip().lower()
    if not re.fullmatch(r"[^@\s]+@[^@\s]+\.[^@\s]+", e):
        raise RegraNegocioError(f"E-mail inválido: {valor}")
    return e


def uf(valor: str) -> str:
    u = obrigatorio(valor, "Estado").upper()
    if u not in UFS:
        raise RegraNegocioError(f"UF inválida: {valor}")
    return u


def maior_de_idade(nascimento: date, hoje: Optional[date] = None) -> None:
    hoje = hoje or date.today()
    idade = hoje.year - nascimento.year - ((hoje.month, hoje.day) < (nascimento.month, nascimento.day))
    if idade < 18:
        raise RegraNegocioError("Pessoa deve ser maior de 18 anos")


def nao_negativo(valor: int, campo: str) -> None:
    if valor < 0:
        raise RegraNegocioError(f"{campo} não pode ser negativo")
