package br.com.murmorar.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;

/**
 * imovel/inquilino persistidos como ids. possuiFatura() fica em ServicoFaturamento (depende das faturas).
 */
public class Contrato {

    private static final BigDecimal CEM = BigDecimal.valueOf(100);

    private int id;
    private int imovelId;
    private int inquilinoId;
    private BigDecimal valorMensal;
    private LocalDate dataInicio;
    private int duracaoMeses;
    private IndiceReajuste indiceReajuste;
    private TipoMulta tipoMulta;
    private BigDecimal valorMulta;
    private LocalDate dataDesocupacao;

    protected Contrato() {
    }

    public Contrato(int imovelId, int inquilinoId, BigDecimal valorMensal, LocalDate dataInicio, int duracaoMeses,
                    IndiceReajuste indiceReajuste, TipoMulta tipoMulta, BigDecimal valorMulta) {
        if (valorMensal == null || valorMensal.signum() <= 0) {
            throw new RegraNegocioException("Valor mensal deve ser positivo");
        }
        if (dataInicio == null) {
            throw new RegraNegocioException("Data de início obrigatória");
        }
        if (duracaoMeses <= 0) {
            throw new RegraNegocioException("Duração deve ser de pelo menos 1 mês");
        }
        if (indiceReajuste == null || tipoMulta == null) {
            throw new RegraNegocioException("Índice de reajuste e tipo de multa são obrigatórios");
        }
        if (valorMulta == null || valorMulta.signum() < 0) {
            throw new RegraNegocioException("Valor da multa não pode ser negativo");
        }
        if (tipoMulta == TipoMulta.PERCENTUAL && valorMulta.compareTo(CEM) > 0) {
            throw new RegraNegocioException("Multa percentual não pode exceder 100%");
        }
        this.imovelId = imovelId;
        this.inquilinoId = inquilinoId;
        this.valorMensal = valorMensal.setScale(2, RoundingMode.HALF_UP);
        this.dataInicio = dataInicio;
        this.duracaoMeses = duracaoMeses;
        this.indiceReajuste = indiceReajuste;
        this.tipoMulta = tipoMulta;
        this.valorMulta = valorMulta;
    }

    public LocalDate getDataFimPrevista() {
        return dataInicio.plusMonths(duracaoMeses).minusDays(1);
    }

    /** Desocupação, se registrada; senão o fim previsto. */
    public LocalDate getDataFimEfetiva() {
        return dataDesocupacao != null ? dataDesocupacao : getDataFimPrevista();
    }

    public boolean estaVigente(YearMonth ref) {
        return !ref.isBefore(YearMonth.from(dataInicio)) && !ref.isAfter(YearMonth.from(getDataFimEfetiva()));
    }

    public boolean estaAtivoEm(LocalDate data) {
        return !data.isBefore(dataInicio) && !data.isAfter(getDataFimEfetiva());
    }

    public boolean sobrepoe(LocalDate inicio, LocalDate fim) {
        return !inicio.isAfter(getDataFimEfetiva()) && !fim.isBefore(dataInicio);
    }

    public void registrarDesocupacao(LocalDate data) {
        if (data == null) {
            throw new RegraNegocioException("Data de desocupação obrigatória");
        }
        if (dataDesocupacao != null) {
            throw new RegraNegocioException("Desocupação já registrada em " + dataDesocupacao);
        }
        if (data.isBefore(dataInicio)) {
            throw new RegraNegocioException("Desocupação anterior ao início do contrato");
        }
        this.dataDesocupacao = data;
    }

    public boolean saiuAntesDoPrazo() {
        return dataDesocupacao != null && dataDesocupacao.isBefore(getDataFimPrevista());
    }

    /**
     * Multa proporcional ao período restante (Lei 8.245/91, art. 4º).
     * VALOR_FIXO: valorMulta x fração restante.
     * PERCENTUAL: valorMulta% do valor total do contrato x fração restante.
     */
    public BigDecimal calcularMulta() {
        if (!saiuAntesDoPrazo()) {
            return BigDecimal.ZERO.setScale(2);
        }
        LocalDate fim = getDataFimPrevista();
        long diasTotais = ChronoUnit.DAYS.between(dataInicio, fim) + 1;
        long diasRestantes = ChronoUnit.DAYS.between(dataDesocupacao, fim);
        BigDecimal base = tipoMulta == TipoMulta.VALOR_FIXO
                ? valorMulta
                : valorMensal.multiply(BigDecimal.valueOf(duracaoMeses)).multiply(valorMulta).divide(CEM);
        return base.multiply(BigDecimal.valueOf(diasRestantes))
                .divide(BigDecimal.valueOf(diasTotais), 2, RoundingMode.HALF_UP);
    }

    /** Vencimento no dia de aniversário do contrato, limitado ao último dia do mês. */
    public Fatura gerarFatura(int faturaId, YearMonth comp) {
        if (!estaVigente(comp)) {
            throw new RegraNegocioException("Contrato " + id + " não está vigente em " + comp);
        }
        int dia = Math.min(dataInicio.getDayOfMonth(), comp.lengthOfMonth());
        return new Fatura(faturaId, id, comp, comp.atDay(dia), valorMensal);
    }

    public int getId() {
        return id;
    }

    public void atribuirId(int id) {
        if (this.id != 0 && this.id != id) {
            throw new IllegalStateException("Id já atribuído");
        }
        this.id = id;
    }

    public int getImovelId() {
        return imovelId;
    }

    public int getInquilinoId() {
        return inquilinoId;
    }

    public BigDecimal getValorMensal() {
        return valorMensal;
    }

    public LocalDate getDataInicio() {
        return dataInicio;
    }

    public int getDuracaoMeses() {
        return duracaoMeses;
    }

    public IndiceReajuste getIndiceReajuste() {
        return indiceReajuste;
    }

    public TipoMulta getTipoMulta() {
        return tipoMulta;
    }

    public BigDecimal getValorMulta() {
        return valorMulta;
    }

    public LocalDate getDataDesocupacao() {
        return dataDesocupacao;
    }
}
