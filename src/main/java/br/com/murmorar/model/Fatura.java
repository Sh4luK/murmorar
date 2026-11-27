package br.com.murmorar.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;

public class Fatura {

    private int id;
    private int contratoId;
    private YearMonth competencia;
    private LocalDate dataVencimento;
    private BigDecimal valorTotal;
    private Recebimento recebimento;

    protected Fatura() {
    }

    Fatura(int id, int contratoId, YearMonth competencia, LocalDate dataVencimento, BigDecimal valorTotal) {
        this.id = id;
        this.contratoId = contratoId;
        this.competencia = competencia;
        this.dataVencimento = dataVencimento;
        this.valorTotal = valorTotal;
    }

    public boolean estaPaga() {
        return recebimento != null;
    }

    public void registrarRecebimento(Recebimento r) {
        if (r == null) {
            throw new RegraNegocioException("Recebimento obrigatório");
        }
        if (estaPaga()) {
            throw new RegraNegocioException("Fatura " + id + " já está paga");
        }
        if (r.getDataPagamento().isAfter(LocalDate.now())) {
            throw new RegraNegocioException("Data de pagamento no futuro");
        }
        // O modelo só comporta um recebimento (0..1): pagamento parcial não é representável.
        if (r.getValorPago().compareTo(valorTotal) < 0) {
            throw new RegraNegocioException("Valor pago inferior ao total da fatura (" + valorTotal + ")");
        }
        this.recebimento = r;
    }

    public int getId() {
        return id;
    }

    public int getContratoId() {
        return contratoId;
    }

    public YearMonth getCompetencia() {
        return competencia;
    }

    public LocalDate getDataVencimento() {
        return dataVencimento;
    }

    public BigDecimal getValorTotal() {
        return valorTotal;
    }

    public Recebimento getRecebimento() {
        return recebimento;
    }
}
