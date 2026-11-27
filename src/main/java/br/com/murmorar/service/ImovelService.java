package br.com.murmorar.service;

import br.com.murmorar.model.Contrato;
import br.com.murmorar.model.Endereco;
import br.com.murmorar.model.Imovel;
import br.com.murmorar.model.RegraNegocioException;
import br.com.murmorar.persistence.Database;
import br.com.murmorar.persistence.JsonStore;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public class ImovelService {

    private final JsonStore store;

    public ImovelService(JsonStore store) {
        this.store = store;
    }

    public Imovel cadastrar(Imovel imovel) {
        return store.escrever(db -> {
            validar(db, imovel);
            imovel.atribuirId(db.proximoId("imovel"));
            db.getImoveis().add(imovel);
            return imovel;
        });
    }

    public Imovel atualizar(int id, Imovel dados) {
        return store.escrever(db -> {
            int idx = indice(db, id);
            dados.atribuirId(id);
            validar(db, dados);
            db.getImoveis().set(idx, dados);
            return dados;
        });
    }

    public void remover(int id) {
        store.escrever(db -> {
            int idx = indice(db, id);
            if (db.getContratos().stream().anyMatch(c -> c.getImovelId() == id)) {
                throw new RegraNegocioException("Imóvel possui contratos registrados");
            }
            db.getImoveis().remove(idx);
            return null;
        });
    }

    public List<Imovel> listar() {
        return store.ler(Database::getImoveis);
    }

    public Optional<Imovel> buscar(int id) {
        return store.ler(db -> db.getImoveis().stream().filter(i -> i.getId() == id).findFirst());
    }

    public List<Imovel> listarDisponiveis(LocalDate ref) {
        return store.ler(db -> db.getImoveis().stream().filter(i -> contratoAtivo(db, i.getId(), ref).isEmpty()).toList());
    }

    public List<Imovel> listarAlugados(LocalDate ref) {
        return store.ler(db -> db.getImoveis().stream().filter(i -> contratoAtivo(db, i.getId(), ref).isPresent()).toList());
    }

    public boolean estaAlugado(int imovelId, LocalDate ref) {
        return getContratoAtivo(imovelId, ref).isPresent();
    }

    public Optional<Contrato> getContratoAtivo(int imovelId, LocalDate ref) {
        return store.ler(db -> contratoAtivo(db, imovelId, ref));
    }

    static Optional<Contrato> contratoAtivo(Database db, int imovelId, LocalDate ref) {
        return db.getContratos().stream()
                .filter(c -> c.getImovelId() == imovelId && c.estaAtivoEm(ref))
                .findFirst();
    }

    private static void validar(Database db, Imovel i) {
        if (db.getProprietarios().stream().noneMatch(p -> p.getId() == i.getProprietarioId())) {
            throw new RegraNegocioException("Proprietário não encontrado: " + i.getProprietarioId());
        }
        Endereco e = i.getEndereco();
        if (e == null) {
            throw new RegraNegocioException("Endereço é obrigatório");
        }
        Validador.obrigatorio(e.getRua(), "Rua");
        Validador.obrigatorio(e.getNumero(), "Número");
        Validador.obrigatorio(e.getBairro(), "Bairro");
        Validador.obrigatorio(e.getCidade(), "Cidade");
        Validador.uf(e.getEstado());
        Validador.naoNegativo(i.getQuartos(), "Quartos");
        Validador.naoNegativo(i.getBanheiros(), "Banheiros");
        Validador.naoNegativo(i.getVagasGaragem(), "Vagas de garagem");
        if (i.getPadrao() == null || i.getTipo() == null) {
            throw new RegraNegocioException("Padrão e tipo são obrigatórios");
        }
        if (!(i.getAreaConstruida() > 0)) {
            throw new RegraNegocioException("Área construída deve ser positiva");
        }
    }

    private static int indice(Database db, int id) {
        List<Imovel> lista = db.getImoveis();
        for (int i = 0; i < lista.size(); i++) {
            if (lista.get(i).getId() == id) {
                return i;
            }
        }
        throw new RegraNegocioException("Imóvel não encontrado: " + id);
    }
}
