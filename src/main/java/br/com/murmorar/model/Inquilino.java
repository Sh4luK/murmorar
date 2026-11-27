package br.com.murmorar.model;

import java.time.LocalDate;
import java.util.List;

/**
 * getContratos()/possuiContratoAtivo() do diagrama ficam em ContratoService:
 * a navegação Inquilino -> Contrato não é persistida (evita ciclo e duplicação no JSON).
 */
public class Inquilino extends Pessoa {

    protected Inquilino() {
    }

    public Inquilino(String nome, String cpf, String rg, LocalDate dataNascimento, String email, List<String> telefones) {
        super(nome, cpf, rg, dataNascimento, email, telefones);
    }
}
