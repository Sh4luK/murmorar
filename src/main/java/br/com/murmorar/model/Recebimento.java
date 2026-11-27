package br.com.murmorar.model;

import java.math.BigDecimal;
import java.time.LocalDate;

public class Recebimento {

    private LocalDate dataPagamento;
    private BigDecimal valorPago;
    private FormaPagamento formaPagamento;

    protected Recebimento() {
    }

    public Recebimento(LocalDate dataPagamento, BigDecimal valorPago, FormaPagamento formaPagamento) {
        if (dataPagamento == null || valorPago == null || formaPagamento == null) {
            throw new RegraNegocioException("Data, valor e forma de pagamento são obrigatórios");
        }
        if (valorPago.signum() <= 0) {
            throw new RegraNegocioException("Valor pago deve ser positivo");
        }
        this.dataPagamento = dataPagamento;
        this.valorPago = valorPago;
        this.formaPagamento = formaPagamento;
    }

    public LocalDate getDataPagamento() {
        return dataPagamento;
    }

    public BigDecimal getValorPago() {
        return valorPago;
    }

    public FormaPagamento getFormaPagamento() {
        return formaPagamento;
    }
}
