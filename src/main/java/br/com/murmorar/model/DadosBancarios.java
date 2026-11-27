package br.com.murmorar.model;

public class DadosBancarios {

    private String banco;
    private String agencia;
    private String conta;
    private TipoConta tipoConta;

    protected DadosBancarios() {
    }

    public DadosBancarios(String banco, String agencia, String conta, TipoConta tipoConta) {
        this.banco = banco;
        this.agencia = agencia;
        this.conta = conta;
        this.tipoConta = tipoConta;
    }

    public String getBanco() {
        return banco;
    }

    public String getAgencia() {
        return agencia;
    }

    public String getConta() {
        return conta;
    }

    public TipoConta getTipoConta() {
        return tipoConta;
    }

    @Override
    public String toString() {
        return banco + " ag. " + agencia + " c/" + (tipoConta == TipoConta.POUPANCA ? "p " : "c ") + conta;
    }
}
