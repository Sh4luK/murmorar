package br.com.murmorar.persistence;

import br.com.murmorar.model.Contrato;
import br.com.murmorar.model.Fatura;
import br.com.murmorar.model.Imovel;
import br.com.murmorar.model.Inquilino;
import br.com.murmorar.model.Proprietario;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Raiz do documento JSON. Um único arquivo garante gravação atômica entre coleções. */
public class Database {

    public static final int VERSAO_ATUAL = 1;

    private int versao = VERSAO_ATUAL;
    private Map<String, Integer> sequencias = new TreeMap<>();
    private List<Proprietario> proprietarios = new ArrayList<>();
    private List<Inquilino> inquilinos = new ArrayList<>();
    private List<Imovel> imoveis = new ArrayList<>();
    private List<Contrato> contratos = new ArrayList<>();
    private List<Fatura> faturas = new ArrayList<>();

    public int proximoId(String sequencia) {
        return sequencias.merge(sequencia, 1, Integer::sum);
    }

    public int getVersao() {
        return versao;
    }

    public List<Proprietario> getProprietarios() {
        return proprietarios;
    }

    public List<Inquilino> getInquilinos() {
        return inquilinos;
    }

    public List<Imovel> getImoveis() {
        return imoveis;
    }

    public List<Contrato> getContratos() {
        return contratos;
    }

    public List<Fatura> getFaturas() {
        return faturas;
    }
}
