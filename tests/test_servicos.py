import tempfile
import unittest
from datetime import date
from decimal import Decimal
from pathlib import Path

from murmorar.banco import JsonStore
from murmorar.modelo import Competencia, FormaPagamento, IndiceReajuste, Recebimento, RegraNegocioError
from murmorar.servicos import (CadastroPessoas, ServicoContratos, ServicoFaturamento, ServicoImoveis,
                               ServicoIndices)
from tests.fixtures import CPF_A, CPF_B, CPF_C, contrato, imovel, inquilino, proprietario


class TestServicos(unittest.TestCase):
    def setUp(self):
        self._dir = tempfile.TemporaryDirectory()
        self.caminho = Path(self._dir.name) / "db.json"
        self._abrir()

    def tearDown(self):
        self.store.fechar()
        self._dir.cleanup()

    def _abrir(self):
        self.store = JsonStore(self.caminho)
        self.pessoas = CadastroPessoas(self.store)
        self.imoveis = ServicoImoveis(self.store)
        self.contratos = ServicoContratos(self.store)
        self.indices = ServicoIndices(self.store)
        self.faturamento = ServicoFaturamento(self.store)

    def _cenario(self):
        p = self.pessoas.cadastrar_proprietario(proprietario()).id
        i = self.pessoas.cadastrar_inquilino(inquilino()).id
        im = self.imoveis.cadastrar(imovel(p)).id
        return p, i, im

    @staticmethod
    def _pago(dia, valor):
        return Recebimento(data_pagamento=dia, valor_pago=Decimal(valor), forma_pagamento=FormaPagamento.PIX)

    def test_cpf_rg_unicos(self):
        self.pessoas.cadastrar_proprietario(proprietario())
        with self.assertRaises(RegraNegocioError):
            self.pessoas.cadastrar_proprietario(proprietario(rg="1111111"))
        with self.assertRaises(RegraNegocioError):
            self.pessoas.cadastrar_proprietario(proprietario(cpf=CPF_C, rg="123456789"))
        self.assertEqual(len(self.pessoas.listar_proprietarios()), 1)
        self.assertEqual(self.pessoas.listar_proprietarios()[0].cpf, "52998224725")

    def test_edicao_ignora_a_si_mesmo(self):
        a = self.pessoas.cadastrar_proprietario(proprietario(rg="1234567"))
        self.pessoas.cadastrar_proprietario(proprietario(cpf=CPF_C, rg="7654321"))
        self.pessoas.atualizar_proprietario(a.id, proprietario(rg="1234567"))
        with self.assertRaises(RegraNegocioError):
            self.pessoas.atualizar_proprietario(a.id, proprietario(cpf=CPF_C, rg="1234567"))

    def test_disponibilidade_do_imovel(self):
        _, i, im = self._cenario()
        outro = self.pessoas.cadastrar_inquilino(inquilino(cpf=CPF_C, rg="5555555")).id
        self.contratos.registrar(contrato(im, i))
        with self.assertRaises(RegraNegocioError):
            self.contratos.registrar(contrato(im, outro, inicio=date(2026, 12, 31)))
        self.contratos.registrar(contrato(im, outro, inicio=date(2027, 1, 1)))
        self.assertTrue(self.imoveis.esta_alugado(im, date(2026, 6, 1)))
        self.assertEqual(len(self.imoveis.listar_disponiveis(date(2026, 6, 1))), 0)

    def test_proprietario_nao_aluga_o_proprio_imovel(self):
        _, _, im = self._cenario()
        mesmo = self.pessoas.cadastrar_inquilino(inquilino(cpf=CPF_A, rg="12.345.678-9")).id
        with self.assertRaises(RegraNegocioError):
            self.contratos.registrar(contrato(im, mesmo))

    def test_fatura_unica_por_competencia(self):
        _, i, im = self._cenario()
        c = self.contratos.registrar(contrato(im, i))
        comp = Competencia(2026, 3)
        self.assertEqual(len(self.faturamento.gerar_faturas(comp)[0]), 1)
        self.assertEqual(len(self.faturamento.gerar_faturas(comp)[0]), 0)
        with self.assertRaises(RegraNegocioError):
            self.faturamento.gerar_fatura(comp, c.id)
        self.assertTrue(self.faturamento.possui_fatura(c.id, comp))

    def test_reajuste_pendente_e_depois_aplicado(self):
        _, i, im = self._cenario()
        c = self.contratos.registrar(contrato(im, i, meses=24))
        geradas, pendencias = self.faturamento.gerar_faturas(Competencia(2027, 1))
        self.assertEqual((len(geradas), len(pendencias)), (0, 1))
        self.indices.registrar(IndiceReajuste.IPCA, Competencia(2026, 12), Decimal("4"))
        f = self.faturamento.gerar_fatura(Competencia(2027, 1), c.id)
        self.assertEqual(f.valor_total, Decimal("1560.00"))
        self.assertEqual(f.id, 1, "id não consumido pela tentativa pendente")

    def test_desocupacao_recalcula_e_remove_futuras(self):
        _, i, im = self._cenario()
        c = self.contratos.registrar(contrato(im, i))
        jan = self.faturamento.gerar_fatura(Competencia(2026, 1), c.id)
        self.faturamento.gerar_fatura(Competencia(2026, 2), c.id)
        self.faturamento.gerar_fatura(Competencia(2026, 3), c.id)
        self.faturamento.registrar_recebimento(jan.id, self._pago(date(2026, 2, 5), "1500"))

        r = self.contratos.registrar_desocupacao(c.id, date(2026, 2, 14))
        self.assertEqual(r.faturas_canceladas, 1)
        self.assertGreater(r.multa, 0)
        fev = r.fatura_recalculada
        self.assertEqual(fev.valor_aluguel, Decimal("750.00"))  # 14 de 28 dias
        self.assertEqual(fev.valor_multa, r.multa)
        self.assertEqual(len(self.faturamento.listar(contrato_id=c.id)), 2)
        self.assertFalse(self.imoveis.esta_alugado(im, date(2026, 3, 1)))

    def test_desocupacao_bloqueada_por_fatura_paga_posterior_com_rollback(self):
        _, i, im = self._cenario()
        c = self.contratos.registrar(contrato(im, i))
        mar = self.faturamento.gerar_fatura(Competencia(2026, 3), c.id)
        self.faturamento.registrar_recebimento(mar.id, self._pago(date(2026, 4, 1), "1500"))
        with self.assertRaises(RegraNegocioError):
            self.contratos.registrar_desocupacao(c.id, date(2026, 2, 10))
        self.assertIsNone(self.contratos.buscar(c.id).data_desocupacao)

    def test_remocao_com_dependentes_bloqueada(self):
        p, i, im = self._cenario()
        self.contratos.registrar(contrato(im, i))
        for acao in (lambda: self.pessoas.remover_proprietario(p), lambda: self.pessoas.remover_inquilino(i),
                     lambda: self.imoveis.remover(im)):
            with self.assertRaises(RegraNegocioError):
                acao()

    def test_persiste_e_reabre(self):
        p, i, im = self._cenario()
        c = self.contratos.registrar(contrato(im, i))
        self.faturamento.gerar_faturas(Competencia(2026, 1))
        self.indices.registrar(IndiceReajuste.IPCA, Competencia(2026, 12), Decimal("4.5"))
        self.store.fechar()
        self._abrir()
        self.assertEqual(self.imoveis.buscar(im).endereco.estado, "SP")
        self.assertEqual(self.pessoas.buscar_proprietario(p).telefones, ["11988887777"])
        self.assertEqual(self.contratos.buscar(c.id).valor_mensal, Decimal("1500.00"))
        self.assertEqual(self.faturamento.listar()[0].competencia, Competencia(2026, 1))
        self.assertEqual(self.indices.listar()["IPCA"]["2026-12"], Decimal("4.5"))
        self.assertEqual(self.pessoas.cadastrar_inquilino(inquilino(cpf=CPF_C, rg="5555555")).id, i + 1)

    def test_leitura_nao_vaza_estado(self):
        p = self.pessoas.cadastrar_proprietario(proprietario())
        self.pessoas.buscar_proprietario(p.id).nome = "Alterado"
        p.nome = "Alterado também"
        self.assertEqual(self.pessoas.buscar_proprietario(p.id).nome, "Ana")

    def test_segunda_instancia_bloqueada(self):
        with self.assertRaises(RuntimeError):
            JsonStore(self.caminho)


if __name__ == "__main__":
    unittest.main()
