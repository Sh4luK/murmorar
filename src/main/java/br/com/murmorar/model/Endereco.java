package br.com.murmorar.model;

import java.util.Locale;

public class Endereco {

    private String rua;
    private String numero;
    private String bairro;
    private String cidade;
    private String estado;

    protected Endereco() {
    }

    public Endereco(String rua, String numero, String bairro, String cidade, String estado) {
        this.rua = limpar(rua);
        this.numero = limpar(numero);
        this.bairro = limpar(bairro);
        this.cidade = limpar(cidade);
        this.estado = estado == null ? null : estado.strip().toUpperCase(Locale.ROOT);
    }

    private static String limpar(String v) {
        return v == null ? null : v.strip();
    }

    public String getRua() {
        return rua;
    }

    public String getNumero() {
        return numero;
    }

    public String getBairro() {
        return bairro;
    }

    public String getCidade() {
        return cidade;
    }

    public String getEstado() {
        return estado;
    }

    @Override
    public String toString() {
        return rua + ", " + numero + " - " + bairro + ", " + cidade + "/" + estado;
    }
}
