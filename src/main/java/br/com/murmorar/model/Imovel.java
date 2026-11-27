package br.com.murmorar.model;

/**
 * proprietario é persistido como proprietarioId (referência por chave no JSON).
 * estaAlugado()/getContratoAtivo() do diagrama ficam em ImovelService, pois dependem dos contratos.
 */
public class Imovel {

    private int id;
    private Endereco endereco;
    private int quartos;
    private int banheiros;
    private int vagasGaragem;
    private int andar;
    private Padrao padrao;
    private TipoImovel tipo;
    private double areaConstruida;
    private String descricao;
    private int proprietarioId;

    protected Imovel() {
    }

    public Imovel(Endereco endereco, int quartos, int banheiros, int vagasGaragem, int andar, Padrao padrao,
                  TipoImovel tipo, double areaConstruida, String descricao, int proprietarioId) {
        this.endereco = endereco;
        this.quartos = quartos;
        this.banheiros = banheiros;
        this.vagasGaragem = vagasGaragem;
        this.andar = andar;
        this.padrao = padrao;
        this.tipo = tipo;
        this.areaConstruida = areaConstruida;
        this.descricao = descricao;
        this.proprietarioId = proprietarioId;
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

    public Endereco getEndereco() {
        return endereco;
    }

    public int getQuartos() {
        return quartos;
    }

    public int getBanheiros() {
        return banheiros;
    }

    public int getVagasGaragem() {
        return vagasGaragem;
    }

    public int getAndar() {
        return andar;
    }

    public Padrao getPadrao() {
        return padrao;
    }

    public TipoImovel getTipo() {
        return tipo;
    }

    public double getAreaConstruida() {
        return areaConstruida;
    }

    public String getDescricao() {
        return descricao;
    }

    public int getProprietarioId() {
        return proprietarioId;
    }
}
