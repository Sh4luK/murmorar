package br.com.murmorar.model;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;

import static org.junit.jupiter.api.Assertions.*;

class ContratoTest {

    private static Contrato contrato(TipoMulta tipo, String multa) {
        return new Contrato(1, 1, new BigDecimal("1000"), LocalDate.of(2026, 1, 31), 12,
                IndiceReajuste.IGPM, tipo, new BigDecimal(multa));
    }

    @Test
    void fimPrevistoEVigencia() {
        Contrato c = contrato(TipoMulta.VALOR_FIXO, "3000");
        assertEquals(LocalDate.of(2027, 1, 30), c.getDataFimPrevista());
        assertFalse(c.estaVigente(YearMonth.of(2025, 12)));
        assertTrue(c.estaVigente(YearMonth.of(2026, 1)));
        assertTrue(c.estaVigente(YearMonth.of(2027, 1)));
        assertFalse(c.estaVigente(YearMonth.of(2027, 2)));
    }

    @Test
    void vencimentoLimitadoAoFimDoMes() {
        Fatura f = contrato(TipoMulta.VALOR_FIXO, "0").gerarFatura(1, YearMonth.of(2026, 2));
        assertEquals(LocalDate.of(2026, 2, 28), f.getDataVencimento());
        assertEquals(new BigDecimal("1000.00"), f.getValorTotal());
    }

    @Test
    void naoGeraFaturaForaDaVigencia() {
        Contrato c = contrato(TipoMulta.VALOR_FIXO, "0");
        assertThrows(RegraNegocioException.class, () -> c.gerarFatura(1, YearMonth.of(2027, 2)));
    }

    @Test
    void multaProporcionalValorFixo() {
        Contrato c = contrato(TipoMulta.VALOR_FIXO, "3650");
        c.registrarDesocupacao(LocalDate.of(2026, 1, 30).plusDays(182)); // 2026-07-31
        // 365 dias totais, 183 restantes
        assertEquals(new BigDecimal("1830.00"), c.calcularMulta());
        assertTrue(c.saiuAntesDoPrazo());
        assertFalse(c.estaVigente(YearMonth.of(2026, 8)));
    }

    @Test
    void multaPercentualSobreValorTotal() {
        Contrato c = contrato(TipoMulta.PERCENTUAL, "10"); // 10% de 12.000 = 1.200
        c.registrarDesocupacao(LocalDate.of(2026, 7, 31));
        assertEquals(new BigDecimal("601.64"), c.calcularMulta()); // 1200 * 183/365
    }

    @Test
    void semMultaNoPrazoOuSemDesocupacao() {
        Contrato c = contrato(TipoMulta.VALOR_FIXO, "3000");
        assertEquals(0, c.calcularMulta().signum());
        c.registrarDesocupacao(c.getDataFimPrevista());
        assertEquals(0, c.calcularMulta().signum());
    }

    @Test
    void desocupacaoInvalida() {
        Contrato c = contrato(TipoMulta.VALOR_FIXO, "0");
        assertThrows(RegraNegocioException.class, () -> c.registrarDesocupacao(LocalDate.of(2026, 1, 1)));
        c.registrarDesocupacao(LocalDate.of(2026, 3, 1));
        assertThrows(RegraNegocioException.class, () -> c.registrarDesocupacao(LocalDate.of(2026, 4, 1)));
    }

    @Test
    void validacoesDeCriacao() {
        assertThrows(RegraNegocioException.class, () -> contrato(TipoMulta.PERCENTUAL, "101"));
        assertThrows(RegraNegocioException.class, () -> new Contrato(1, 1, BigDecimal.ZERO, LocalDate.now(), 12,
                IndiceReajuste.IPCA, TipoMulta.VALOR_FIXO, BigDecimal.ZERO));
        assertThrows(RegraNegocioException.class, () -> new Contrato(1, 1, BigDecimal.TEN, LocalDate.now(), 0,
                IndiceReajuste.IPCA, TipoMulta.VALOR_FIXO, BigDecimal.ZERO));
    }

    @Test
    void recebimento() {
        Fatura f = contrato(TipoMulta.VALOR_FIXO, "0").gerarFatura(1, YearMonth.of(2026, 1));
        assertThrows(RegraNegocioException.class, () -> f.registrarRecebimento(
                new Recebimento(LocalDate.of(2026, 1, 31), new BigDecimal("999.99"), FormaPagamento.PIX)));
        f.registrarRecebimento(new Recebimento(LocalDate.of(2026, 1, 31), new BigDecimal("1000"), FormaPagamento.PIX));
        assertTrue(f.estaPaga());
        assertThrows(RegraNegocioException.class, () -> f.registrarRecebimento(
                new Recebimento(LocalDate.of(2026, 1, 31), new BigDecimal("1000"), FormaPagamento.PIX)));
    }
}
