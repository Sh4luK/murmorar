package br.com.murmorar.model;

import java.time.LocalDate;
import java.util.List;

public class Proprietario extends Pessoa {

    private DadosBancarios dadosBancarios;

    protected Proprietario() {
    }

    public Proprietario(String nome, String cpf, String rg, LocalDate dataNascimento, String email,
                        List<String> telefones, DadosBancarios dadosBancarios) {
        super(nome, cpf, rg, dataNascimento, email, telefones);
        this.dadosBancarios = dadosBancarios;
    }

    public DadosBancarios getDadosBancarios() {
        return dadosBancarios;
    }

    public void setDadosBancarios(DadosBancarios dadosBancarios) {
        this.dadosBancarios = dadosBancarios;
    }
}
