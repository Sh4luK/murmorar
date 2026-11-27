package br.com.murmorar.service;

import br.com.murmorar.model.Contrato;
import br.com.murmorar.model.Fatura;
import br.com.murmorar.model.Imovel;
import br.com.murmorar.model.Inquilino;
import br.com.murmorar.model.Proprietario;
import br.com.murmorar.model.RegraNegocioException;
import br.com.murmorar.persistence.Database;
import br.com.murmorar.persistence.JsonStore;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;

public class ContratoService {

    public record ResultadoDesocupacao(Contrato contrato, BigDecimal multa, int faturasCanceladas) {
    }

    private final JsonStore store;

    public ContratoService(JsonStore store) {
        this.store = store;
    }

    public Contrato registrar(Contrato c) {
        return store.escrever(db -> {
            Imovel imovel = db.getImoveis().stream().filter(i -> i.getId() == c.getImovelId()).findFirst()
                    .orElseThrow(() -> new RegraNegocioException("Imóvel não encontrado: " + c.getImovelId()));
            Inquilino inquilino = db.getInquilinos().stream().filter(i -> i.getId() == c.getInquilinoId()).findFirst()
                    .orElseThrow(() -> new RegraNegocioException("Inquilino não encontrado: " + c.getInquilinoId()));
            Proprietario dono = db.getProprietarios().stream().filter(p -> p.getId() == imovel.getProprietarioId())
                    .findFirst().orElseThrow();
            if (dono.getCpf().equals(inquilino.getCpf())) {
                throw new RegraNegocioException("Inquilino é o próprio proprietário do imóvel");
            }
            verificarDisponibilidade(db, c.getImovelId(), c.getDataInicio(), c.getDataFimPrevista(), 0);
            c.atribuirId(db.proximoId("contrato"));
            db.getContratos().add(c);
            return c;
        });
    }

    public ResultadoDesocupacao registrarDesocupacao(int contratoId, LocalDate data) {
        return store.escrever(db -> {
            Contrato c = contrato(db, contratoId);
            c.registrarDesocupacao(data);
            // Permanência além do prazo não pode invadir outro contrato do mesmo imóvel.
            verificarDisponibilidade(db, c.getImovelId(), c.getDataInicio(), data, c.getId());

            YearMonth ultima = YearMonth.from(data);
            List<Fatura> posteriores = db.getFaturas().stream()
                    .filter(f -> f.getContratoId() == contratoId && f.getCompetencia().isAfter(ultima))
                    .toList();
            if (posteriores.stream().anyMatch(Fatura::estaPaga)) {
                throw new RegraNegocioException("Existem faturas pagas com competência posterior à desocupação");
            }
            db.getFaturas().removeAll(posteriores);
            return new ResultadoDesocupacao(c, c.calcularMulta(), posteriores.size());
        });
    }

    public List<Contrato> listar() {
        return store.ler(Database::getContratos);
    }

    public Optional<Contrato> buscar(int id) {
        return store.ler(db -> db.getContratos().stream().filter(c -> c.getId() == id).findFirst());
    }

    public List<Contrato> getContratosDoInquilino(int inquilinoId) {
        return store.ler(db -> db.getContratos().stream().filter(c -> c.getInquilinoId() == inquilinoId).toList());
    }

    public List<Contrato> getContratosDoImovel(int imovelId) {
        return store.ler(db -> db.getContratos().stream().filter(c -> c.getImovelId() == imovelId).toList());
    }

    public boolean possuiContratoAtivo(int inquilinoId, LocalDate ref) {
        return store.ler(db -> db.getContratos().stream()
                .anyMatch(c -> c.getInquilinoId() == inquilinoId && c.estaAtivoEm(ref)));
    }

    private static void verificarDisponibilidade(Database db, int imovelId, LocalDate inicio, LocalDate fim, int ignorarId) {
        db.getContratos().stream()
                .filter(o -> o.getImovelId() == imovelId && o.getId() != ignorarId && o.sobrepoe(inicio, fim))
                .findFirst()
                .ifPresent(o -> {
                    throw new RegraNegocioException("Imóvel indisponível: conflito com contrato " + o.getId()
                            + " (" + o.getDataInicio() + " a " + o.getDataFimEfetiva() + ")");
                });
    }

    static Contrato contrato(Database db, int id) {
        return db.getContratos().stream().filter(c -> c.getId() == id).findFirst()
                .orElseThrow(() -> new RegraNegocioException("Contrato não encontrado: " + id));
    }
}
