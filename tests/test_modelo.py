import unittest
from datetime import date
from decimal import Decimal

from murmorar.modelo import (Competencia, FormaPagamento, IndiceReajuste, Recebimento, RegraNegocioError, TipoMulta,
                             somar_meses)
from murmorar import validacao
from tests.fixtures import contrato

SEM_INDICE = lambda indice, comp: None  # noqa: E731


class TestCompetencia(unittest.TestCase):
    def test_parse_e_aritmetica(self):
        c = Competencia.parse("02/2026")
        self.assertEqual(c, Competencia.parse("2026-02"))
        self.assertEqual(c.dias, 28)
        self.assertEqual(c.somar(11), Competencia(2027, 1))
        self.assertEqual(c.somar(-2), Competencia(2025, 12))
        self.assertEqual(Competencia(2026, 1).meses_ate(Competencia(2027, 1)), 12)
        with self.assertRaises(ValueError):
            Competencia.parse("13/2026")

    def test_somar_meses_limita_dia(self):
        self.assertEqual(somar_meses(date(2026, 1, 31), 1), date(2026, 2, 28))


class TestValidacao(unittest.TestCase):
    def test_cpf(self):
        self.assertEqual(validacao.cpf("529.982.247-25"), "52998224725")
        for invalido in ("123.456.789-00", "111.111.111-11", "123"):
            with self.assertRaises(RegraNegocioError):
                validacao.cpf(invalido)

    def test_maior_de_idade(self):
        validacao.maior_de_idade(date(2008, 11, 27), hoje=date(2026, 11, 27))
        with self.assertRaises(RegraNegocioError):
            validacao.maior_de_idade(date(2008, 11, 28), hoje=date(2026, 11, 27))


class TestContrato(unittest.TestCase):
    def test_prazos_e_vigencia(self):
        c = contrato(inicio=date(2026, 1, 31))
        self.assertEqual(c.data_fim_prevista(), date(2027, 1, 30))
        self.assertFalse(c.esta_vigente(Competencia(2025, 12)))
        self.assertTrue(c.esta_vigente(Competencia(2027, 1)))
        self.assertFalse(c.esta_vigente(Competencia(2027, 2)))

    def test_fatura_mes_cheio_vence_no_mes_seguinte(self):
        f = contrato().gerar_fatura(1, Competencia(2026, 3), SEM_INDICE)
        self.assertEqual(f.valor_total, Decimal("1500.00"))
        self.assertEqual(f.data_vencimento, date(2026, 4, 10))

    def test_pro_rata_primeiro_mes(self):
        f = contrato(inicio=date(2026, 4, 16)).gerar_fatura(1, Competencia(2026, 4), SEM_INDICE)
        self.assertEqual(f.valor_aluguel, Decimal("750.00"))  # 15 de 30 dias

    def test_multa_proporcional_valor_fixo(self):
        c = contrato(multa="3650")
        c.registrar_desocupacao(date(2026, 7, 1))
        # 365 dias totais, 183 restantes (01/07 a 31/12)
        self.assertEqual(c.calcular_multa(), Decimal("1830.00"))

    def test_multa_percentual(self):
        c = contrato(valor="1000", tipo_multa=TipoMulta.PERCENTUAL, multa="10")  # 10% de 12.000
        c.registrar_desocupacao(date(2026, 7, 1))
        self.assertEqual(c.calcular_multa(), Decimal("601.64"))  # 1200 x 183/365

    def test_fatura_do_mes_da_saida_tem_pro_rata_e_multa(self):
        c = contrato(valor="3000", multa="3650")
        c.registrar_desocupacao(date(2026, 6, 10))
        f = c.gerar_fatura(1, Competencia(2026, 6), SEM_INDICE)
        self.assertEqual(f.valor_aluguel, Decimal("1000.00"))  # 10 de 30 dias
        self.assertEqual(f.valor_multa, c.calcular_multa())
        self.assertFalse(c.esta_vigente(Competencia(2026, 7)))

    def test_sem_multa_no_prazo(self):
        c = contrato()
        c.registrar_desocupacao(c.data_fim_prevista())
        self.assertEqual(c.calcular_multa(), Decimal("0.00"))

    def test_reajuste_anual(self):
        c = contrato(valor="1000", meses=30, indice=IndiceReajuste.IGPM)
        taxas = {(IndiceReajuste.IGPM, Competencia(2026, 12)): Decimal("5"),
                 (IndiceReajuste.IGPM, Competencia(2027, 12)): Decimal("-1")}
        consulta = lambda i, comp: taxas.get((i, comp))  # noqa: E731
        self.assertEqual(c.valor_reajustado(Competencia(2026, 12), consulta), Decimal("1000.00"))
        self.assertEqual(c.valor_reajustado(Competencia(2027, 1), consulta), Decimal("1050.00"))
        self.assertEqual(c.valor_reajustado(Competencia(2028, 1), consulta), Decimal("1039.50"))
        with self.assertRaises(RegraNegocioError):
            c.valor_reajustado(Competencia(2027, 1), SEM_INDICE)

    def test_validacoes(self):
        with self.assertRaises(RegraNegocioError):
            contrato(tipo_multa=TipoMulta.PERCENTUAL, multa="101")
        with self.assertRaises(RegraNegocioError):
            contrato(valor="0")
        with self.assertRaises(RegraNegocioError):
            contrato(meses=0)
        c = contrato()
        with self.assertRaises(RegraNegocioError):
            c.registrar_desocupacao(date(2025, 12, 31))

    def test_recebimento(self):
        f = contrato().gerar_fatura(1, Competencia(2026, 1), SEM_INDICE)
        hoje = date(2026, 2, 10)
        with self.assertRaises(RegraNegocioError):
            f.registrar_recebimento(Recebimento(data_pagamento=hoje, valor_pago=Decimal("1499.99"),
                                                forma_pagamento=FormaPagamento.PIX), hoje)
        with self.assertRaises(RegraNegocioError):
            f.registrar_recebimento(Recebimento(data_pagamento=date(2026, 2, 11), valor_pago=Decimal("1500"),
                                                forma_pagamento=FormaPagamento.PIX), hoje)
        f.registrar_recebimento(Recebimento(data_pagamento=hoje, valor_pago=Decimal("1500"),
                                            forma_pagamento=FormaPagamento.PIX), hoje)
        self.assertTrue(f.esta_paga())
        with self.assertRaises(RegraNegocioError):
            f.registrar_recebimento(Recebimento(data_pagamento=hoje, valor_pago=Decimal("1500"),
                                                forma_pagamento=FormaPagamento.PIX), hoje)


if __name__ == "__main__":
    unittest.main()
