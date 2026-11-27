package br.com.murmorar.model;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public abstract class Pessoa {

    private int id;
    private String nome;
    private String cpf;
    private String rg;
    private LocalDate dataNascimento;
    private String email;
    private List<String> telefones = new ArrayList<>();

    protected Pessoa() {
    }

    protected Pessoa(String nome, String cpf, String rg, LocalDate dataNascimento, String email, List<String> telefones) {
        this.nome = nome;
        this.cpf = cpf;
        this.rg = rg;
        this.dataNascimento = dataNascimento;
        this.email = email;
        if (telefones != null) {
            telefones.forEach(this::adicionarTelefone);
        }
    }

    public final void adicionarTelefone(String tel) {
        String normalizado = normalizarTelefone(tel);
        if (!telefones.contains(normalizado)) {
            telefones.add(normalizado);
        }
    }

    public void removerTelefone(String tel) {
        if (!telefones.remove(normalizarTelefone(tel))) {
            throw new RegraNegocioException("Telefone não cadastrado: " + tel);
        }
    }

    static String normalizarTelefone(String tel) {
        String digitos = tel == null ? "" : tel.replaceAll("\\D", "");
        if (digitos.length() != 10 && digitos.length() != 11) {
            throw new RegraNegocioException("Telefone inválido (use DDD + número): " + tel);
        }
        return digitos;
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

    public String getNome() {
        return nome;
    }

    public void setNome(String nome) {
        this.nome = nome;
    }

    public String getCpf() {
        return cpf;
    }

    public void setCpf(String cpf) {
        this.cpf = cpf;
    }

    public String getRg() {
        return rg;
    }

    public void setRg(String rg) {
        this.rg = rg;
    }

    public LocalDate getDataNascimento() {
        return dataNascimento;
    }

    public void setDataNascimento(LocalDate dataNascimento) {
        this.dataNascimento = dataNascimento;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public List<String> getTelefones() {
        return Collections.unmodifiableList(telefones);
    }
}
