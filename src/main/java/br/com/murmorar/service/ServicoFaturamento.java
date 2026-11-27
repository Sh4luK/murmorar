package br.com.murmorar.service;

import br.com.murmorar.model.Contrato;
import br.com.murmorar.model.Fatura;
import br.com.murmorar.model.Recebimento;
import br.com.murmorar.model.RegraNegocioException;
import br.com.murmorar.persistence.Database;
import br.com.murmorar.persistence.JsonStore;

import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/** Garante a restrição {contrato, competencia} único. */
public class ServicoFaturamento {

    private final JsonStore store;

    public ServicoFaturamento(JsonStore store) {
        this.store = store;
    }

    /** Escopo: todos os contratos vigentes na competência. Ignora os que já possuem fatura. */
    public List<Fatura> gerarFaturas(YearMonth comp) {
        return store.escrever(db -> {
            List<Fatura> geradas = new ArrayList<>();
            for (Contrato c : db.getContratos()) {
                if (c.estaVigente(comp) && !possuiFatura(db, c.getId(), comp)) {
                    geradas.add(criar(db, c, comp));
                }
            }
            return geradas;
        });
    }

    /** Escopo: um contrato específico. */
    public Fatura gerarFatura(YearMonth comp, int contratoId) {
        return store.escrever(db -> {
            Contrato c = ContratoService.contrato(db, contratoId);
            if (possuiFatura(db, contratoId, comp)) {
                throw new RegraNegocioException("Já existe fatura do contrato " + contratoId + " em " + comp);
            }
            return criar(db, c, comp);
        });
    }

    public Fatura registrarRecebimento(int faturaId, Recebimento r) {
        return store.escrever(db -> {
            Fatura f = db.getFaturas().stream().filter(x -> x.getId() == faturaId).findFirst()
                    .orElseThrow(() -> new RegraNegocioException("Fatura não encontrada: " + faturaId));
            f.registrarRecebimento(r);
            return f;
        });
    }

    public boolean possuiFatura(int contratoId, YearMonth comp) {
        return store.ler(db -> possuiFatura(db, contratoId, comp));
    }

    public Optional<Fatura> buscar(int id) {
        return store.ler(db -> db.getFaturas().stream().filter(f -> f.getId() == id).findFirst());
    }

    public List<Fatura> listar(Integer contratoId, YearMonth comp, boolean somenteEmAberto) {
        return store.ler(db -> db.getFaturas().stream()
                .filter(f -> contratoId == null || f.getContratoId() == contratoId)
                .filter(f -> comp == null || f.getCompetencia().equals(comp))
                .filter(f -> !somenteEmAberto || !f.estaPaga())
                .sorted(Comparator.comparing(Fatura::getCompetencia).thenComparing(Fatura::getContratoId))
                .toList());
    }

    private static Fatura criar(Database db, Contrato c, YearMonth comp) {
        Fatura f = c.gerarFatura(db.proximoId("fatura"), comp);
        db.getFaturas().add(f);
        return f;
    }

    private static boolean possuiFatura(Database db, int contratoId, YearMonth comp) {
        return db.getFaturas().stream().anyMatch(f -> f.getContratoId() == contratoId && f.getCompetencia().equals(comp));
    }
}
