package br.com.murmorar.service;

import br.com.murmorar.model.*;
import br.com.murmorar.persistence.JsonStore;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

import static br.com.murmorar.service.Fixtures.*;
import static org.junit.jupiter.api.Assertions.*;

class ServicosTest {

    @TempDir
    Path dir;

    private JsonStore store;
    private CadastroPessoas pessoas;
    private ImovelService imoveis;
    private ContratoService contratos;
    private ServicoFaturamento faturamento;

    @BeforeEach
    void setUp() throws Exception {
        abrir();
    }

    @AfterEach
    void tearDown() throws Exception {
        store.close();
    }

    private void abrir() throws Exception {
        store = new JsonStore(dir.resolve("db.json"));
        pessoas = new CadastroPessoas(store);
        imoveis = new ImovelService(store);
        contratos = new ContratoService(store);
        faturamento = new ServicoFaturamento(store);
    }

    private int[] cenario() {
        int p = pessoas.cadastrarProprietario(proprietario(CPF_A, "12.345.678-9")).getId();
        int i = pessoas.cadastrarInquilino(inquilino(CPF_B, "98.765.432-1")).getId();
        int im = imoveis.cadastrar(imovel(p)).getId();
        return new int[]{p, i, im};
    }

    @Test
    void cpfERgUnicosEntreProprietarios() {
        pessoas.cadastrarProprietario(proprietario(CPF_A, "12.345.678-9"));
        assertThrows(RegraNegocioException.class, () -> pessoas.cadastrarProprietario(proprietario(CPF_A, "11111111")));
        assertThrows(RegraNegocioException.class, () -> pessoas.cadastrarProprietario(proprietario(CPF_C, "123456789")));
        assertEquals(1, pessoas.listarProprietarios().size());
        assertEquals("52998224725", pessoas.listarProprietarios().get(0).getCpf());
    }

    @Test
    void cpfInvalidoRejeitado() {
        assertThrows(RegraNegocioException.class, () -> pessoas.cadastrarInquilino(inquilino("123.456.789-00", "1234567")));
    }

    @Test
    void edicaoMantemUnicidadeExcluindoASiMesmo() {
        Proprietario a = pessoas.cadastrarProprietario(proprietario(CPF_A, "1234567"));
        pessoas.cadastrarProprietario(proprietario(CPF_C, "7654321"));
        pessoas.atualizarProprietario(a.getId(), proprietario(CPF_A, "1234567"));
        assertThrows(RegraNegocioException.class,
                () -> pessoas.atualizarProprietario(a.getId(), proprietario(CPF_C, "1234567")));
    }

    @Test
    void contratoVerificaDisponibilidade() {
        int[] c = cenario();
        int outro = pessoas.cadastrarInquilino(inquilino(CPF_C, "5555555")).getId();
        contratos.registrar(contrato(c[2], c[1], LocalDate.of(2026, 1, 1), 12));
        assertThrows(RegraNegocioException.class,
                () -> contratos.registrar(contrato(c[2], outro, LocalDate.of(2026, 12, 31), 12)));
        contratos.registrar(contrato(c[2], outro, LocalDate.of(2027, 1, 1), 12));
        assertTrue(imoveis.estaAlugado(c[2], LocalDate.of(2026, 6, 1)));
        assertEquals(2, contratos.listar().size());
    }

    @Test
    void proprietarioNaoPodeAlugarOProprioImovel() {
        int[] c = cenario();
        int mesmo = pessoas.cadastrarInquilino(inquilino(CPF_A, "12.345.678-9")).getId();
        assertThrows(RegraNegocioException.class,
                () -> contratos.registrar(contrato(c[2], mesmo, LocalDate.of(2026, 1, 1), 12)));
    }

    @Test
    void faturaUnicaPorCompetencia() {
        int[] c = cenario();
        Contrato k = contratos.registrar(contrato(c[2], c[1], LocalDate.of(2026, 1, 15), 12));
        YearMonth comp = YearMonth.of(2026, 3);
        assertEquals(1, faturamento.gerarFaturas(comp).size());
        assertEquals(0, faturamento.gerarFaturas(comp).size());
        assertThrows(RegraNegocioException.class, () -> faturamento.gerarFatura(comp, k.getId()));
        assertTrue(faturamento.possuiFatura(k.getId(), comp));
        assertEquals(0, faturamento.gerarFaturas(YearMonth.of(2025, 12)).size());
    }

    @Test
    void desocupacaoCalculaMultaERemoveFaturasFuturasEmAberto() {
        int[] c = cenario();
        Contrato k = contratos.registrar(contrato(c[2], c[1], LocalDate.of(2026, 1, 1), 12));
        Fatura jan = faturamento.gerarFatura(YearMonth.of(2026, 1), k.getId());
        faturamento.gerarFatura(YearMonth.of(2026, 2), k.getId());
        faturamento.gerarFatura(YearMonth.of(2026, 3), k.getId());
        faturamento.registrarRecebimento(jan.getId(),
                new Recebimento(LocalDate.of(2026, 1, 5), new BigDecimal("1500"), FormaPagamento.PIX));

        ContratoService.ResultadoDesocupacao r = contratos.registrarDesocupacao(k.getId(), LocalDate.of(2026, 2, 10));
        assertEquals(1, r.faturasCanceladas());
        assertTrue(r.multa().signum() > 0);
        assertEquals(2, faturamento.listar(k.getId(), null, false).size());
        assertFalse(imoveis.estaAlugado(c[2], LocalDate.of(2026, 3, 1)));
    }

    @Test
    void desocupacaoBloqueadaPorFaturaPagaPosterior() {
        int[] c = cenario();
        Contrato k = contratos.registrar(contrato(c[2], c[1], LocalDate.of(2026, 1, 1), 12));
        Fatura mar = faturamento.gerarFatura(YearMonth.of(2026, 3), k.getId());
        faturamento.registrarRecebimento(mar.getId(),
                new Recebimento(LocalDate.of(2026, 3, 1), new BigDecimal("1500"), FormaPagamento.BOLETO));
        assertThrows(RegraNegocioException.class,
                () -> contratos.registrarDesocupacao(k.getId(), LocalDate.of(2026, 2, 10)));
        assertNull(contratos.buscar(k.getId()).orElseThrow().getDataDesocupacao(), "rollback da transação");
    }

    @Test
    void remocaoComDependentesBloqueada() {
        int[] c = cenario();
        contratos.registrar(contrato(c[2], c[1], LocalDate.of(2026, 1, 1), 12));
        assertThrows(RegraNegocioException.class, () -> pessoas.removerProprietario(c[0]));
        assertThrows(RegraNegocioException.class, () -> pessoas.removerInquilino(c[1]));
        assertThrows(RegraNegocioException.class, () -> imoveis.remover(c[2]));
    }

    @Test
    void persisteEReabre() throws Exception {
        int[] c = cenario();
        Contrato k = contratos.registrar(contrato(c[2], c[1], LocalDate.of(2026, 1, 1), 12));
        faturamento.gerarFaturas(YearMonth.of(2026, 1));
        store.close();
        abrir();
        assertEquals("SP", imoveis.buscar(c[2]).orElseThrow().getEndereco().getEstado());
        assertEquals(List.of("11988887777"), pessoas.buscarProprietario(c[0]).orElseThrow().getTelefones());
        assertEquals(new BigDecimal("1500.00"), contratos.buscar(k.getId()).orElseThrow().getValorMensal());
        assertEquals(YearMonth.of(2026, 1), faturamento.listar(null, null, false).get(0).getCompetencia());
        // sequência continua após reabrir
        assertEquals(c[1] + 1, pessoas.cadastrarInquilino(inquilino(CPF_C, "5555555")).getId());
    }

    @Test
    void leituraNaoVazaEstadoMutavel() {
        Proprietario p = pessoas.cadastrarProprietario(proprietario(CPF_A, "1234567"));
        pessoas.buscarProprietario(p.getId()).orElseThrow().setNome("Alterado fora da transação");
        assertEquals("Ana", pessoas.buscarProprietario(p.getId()).orElseThrow().getNome());
    }

    @Test
    void segundaInstanciaBloqueada() {
        assertThrows(IllegalStateException.class, () -> new JsonStore(dir.resolve("db.json")));
    }
}
