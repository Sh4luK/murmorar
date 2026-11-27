package br.com.murmorar.service;

import br.com.murmorar.model.DadosBancarios;
import br.com.murmorar.model.Inquilino;
import br.com.murmorar.model.Pessoa;
import br.com.murmorar.model.Proprietario;
import br.com.murmorar.model.RegraNegocioException;
import br.com.murmorar.persistence.Database;
import br.com.murmorar.persistence.JsonStore;

import java.util.List;
import java.util.Optional;

/**
 * Unicidade de CPF/RG aplicada dentro de cada papel (proprietário e inquilino separadamente):
 * a mesma pessoa pode ser proprietária de um imóvel e inquilina de outro.
 */
public class CadastroPessoas {

    private static final String SEQ_PESSOA = "pessoa";

    private final JsonStore store;

    public CadastroPessoas(JsonStore store) {
        this.store = store;
    }

    // ---------- Proprietário ----------

    public Proprietario cadastrarProprietario(Proprietario p) {
        return store.escrever(db -> {
            validarProprietario(p);
            validarCpfRgUnicos(db.getProprietarios(), p);
            p.atribuirId(db.proximoId(SEQ_PESSOA));
            db.getProprietarios().add(p);
            return p;
        });
    }

    public Proprietario atualizarProprietario(int id, Proprietario dados) {
        return store.escrever(db -> {
            int idx = indice(db.getProprietarios(), id, "Proprietário");
            dados.atribuirId(id);
            validarProprietario(dados);
            validarCpfRgUnicos(db.getProprietarios(), dados);
            db.getProprietarios().set(idx, dados);
            return dados;
        });
    }

    public void removerProprietario(int id) {
        store.escrever(db -> {
            int idx = indice(db.getProprietarios(), id, "Proprietário");
            if (db.getImoveis().stream().anyMatch(i -> i.getProprietarioId() == id)) {
                throw new RegraNegocioException("Proprietário possui imóveis cadastrados");
            }
            db.getProprietarios().remove(idx);
            return null;
        });
    }

    public List<Proprietario> listarProprietarios() {
        return store.ler(Database::getProprietarios);
    }

    public Optional<Proprietario> buscarProprietario(int id) {
        return store.ler(db -> porId(db.getProprietarios(), id));
    }

    public Optional<Proprietario> buscarProprietarioPorCpf(String cpf) {
        String n = Validador.cpf(cpf);
        return store.ler(db -> db.getProprietarios().stream().filter(p -> p.getCpf().equals(n)).findFirst());
    }

    // ---------- Inquilino ----------

    public Inquilino cadastrarInquilino(Inquilino i) {
        return store.escrever(db -> {
            validarPessoa(i);
            validarCpfRgUnicos(db.getInquilinos(), i);
            i.atribuirId(db.proximoId(SEQ_PESSOA));
            db.getInquilinos().add(i);
            return i;
        });
    }

    public Inquilino atualizarInquilino(int id, Inquilino dados) {
        return store.escrever(db -> {
            int idx = indice(db.getInquilinos(), id, "Inquilino");
            dados.atribuirId(id);
            validarPessoa(dados);
            validarCpfRgUnicos(db.getInquilinos(), dados);
            db.getInquilinos().set(idx, dados);
            return dados;
        });
    }

    public void removerInquilino(int id) {
        store.escrever(db -> {
            int idx = indice(db.getInquilinos(), id, "Inquilino");
            if (db.getContratos().stream().anyMatch(c -> c.getInquilinoId() == id)) {
                throw new RegraNegocioException("Inquilino possui contratos registrados");
            }
            db.getInquilinos().remove(idx);
            return null;
        });
    }

    public List<Inquilino> listarInquilinos() {
        return store.ler(Database::getInquilinos);
    }

    public Optional<Inquilino> buscarInquilino(int id) {
        return store.ler(db -> porId(db.getInquilinos(), id));
    }

    public Optional<Inquilino> buscarInquilinoPorCpf(String cpf) {
        String n = Validador.cpf(cpf);
        return store.ler(db -> db.getInquilinos().stream().filter(p -> p.getCpf().equals(n)).findFirst());
    }

    // ---------- Regras ----------

    private static void validarProprietario(Proprietario p) {
        validarPessoa(p);
        DadosBancarios d = p.getDadosBancarios();
        if (d == null) {
            throw new RegraNegocioException("Dados bancários são obrigatórios");
        }
        Validador.obrigatorio(d.getBanco(), "Banco");
        Validador.obrigatorio(d.getAgencia(), "Agência");
        Validador.obrigatorio(d.getConta(), "Conta");
        if (d.getTipoConta() == null) {
            throw new RegraNegocioException("Tipo de conta é obrigatório");
        }
    }

    private static void validarPessoa(Pessoa p) {
        p.setNome(Validador.obrigatorio(p.getNome(), "Nome"));
        p.setCpf(Validador.cpf(p.getCpf()));
        p.setRg(Validador.rg(p.getRg()));
        p.setEmail(Validador.email(p.getEmail()));
        Validador.maiorDeIdade(p.getDataNascimento());
    }

    private static void validarCpfRgUnicos(List<? extends Pessoa> existentes, Pessoa p) {
        for (Pessoa outra : existentes) {
            if (outra.getId() == p.getId()) {
                continue;
            }
            if (outra.getCpf().equals(p.getCpf())) {
                throw new RegraNegocioException("CPF já cadastrado (id " + outra.getId() + ")");
            }
            if (outra.getRg().equals(p.getRg())) {
                throw new RegraNegocioException("RG já cadastrado (id " + outra.getId() + ")");
            }
        }
    }

    private static <P extends Pessoa> Optional<P> porId(List<P> lista, int id) {
        return lista.stream().filter(p -> p.getId() == id).findFirst();
    }

    private static int indice(List<? extends Pessoa> lista, int id, String entidade) {
        for (int i = 0; i < lista.size(); i++) {
            if (lista.get(i).getId() == id) {
                return i;
            }
        }
        throw new RegraNegocioException(entidade + " não encontrado: " + id);
    }
}
