package br.com.murmorar.ui;

import br.com.murmorar.model.Contrato;
import br.com.murmorar.model.DadosBancarios;
import br.com.murmorar.model.Endereco;
import br.com.murmorar.model.Fatura;
import br.com.murmorar.model.FormaPagamento;
import br.com.murmorar.model.Imovel;
import br.com.murmorar.model.IndiceReajuste;
import br.com.murmorar.model.Inquilino;
import br.com.murmorar.model.Padrao;
import br.com.murmorar.model.Pessoa;
import br.com.murmorar.model.Proprietario;
import br.com.murmorar.model.Recebimento;
import br.com.murmorar.model.RegraNegocioException;
import br.com.murmorar.model.TipoConta;
import br.com.murmorar.model.TipoImovel;
import br.com.murmorar.model.TipoMulta;
import br.com.murmorar.service.CadastroPessoas;
import br.com.murmorar.service.ContratoService;
import br.com.murmorar.service.ImovelService;
import br.com.murmorar.service.ServicoFaturamento;

import java.io.PrintStream;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Scanner;

public class ConsoleApp {

    private final CadastroPessoas pessoas;
    private final ImovelService imoveis;
    private final ContratoService contratos;
    private final ServicoFaturamento faturamento;
    private final Entrada in;
    private final PrintStream out;

    public ConsoleApp(CadastroPessoas pessoas, ImovelService imoveis, ContratoService contratos,
                      ServicoFaturamento faturamento, Scanner scanner, PrintStream out) {
        this.pessoas = pessoas;
        this.imoveis = imoveis;
        this.contratos = contratos;
        this.faturamento = faturamento;
        this.in = new Entrada(scanner, out);
        this.out = out;
    }

    public void executar() {
        try {
            menu("MürMorar", new String[]{"Proprietários", "Inquilinos", "Imóveis", "Contratos", "Faturas"},
                    this::menuProprietarios, this::menuInquilinos, this::menuImoveis, this::menuContratos, this::menuFaturas);
        } catch (Entrada.FimDaEntrada e) {
            out.println();
        }
    }

    // ---------- infraestrutura de menu ----------

    private void menu(String titulo, String[] opcoes, Runnable... acoes) {
        while (true) {
            out.println();
            out.println("== " + titulo + " ==");
            for (int i = 0; i < opcoes.length; i++) {
                out.println((i + 1) + ") " + opcoes[i]);
            }
            out.println("0) Voltar/Sair");
            int op = in.inteiro("Opção", null);
            if (op == 0) {
                return;
            }
            if (op < 1 || op > acoes.length) {
                out.println("Opção inválida.");
                continue;
            }
            try {
                acoes[op - 1].run();
            } catch (RegraNegocioException e) {
                out.println("ERRO: " + e.getMessage());
            }
        }
    }

    // ---------- Proprietários ----------

    private void menuProprietarios() {
        menu("Proprietários", new String[]{"Listar", "Cadastrar", "Editar", "Remover", "Buscar por CPF"},
                () -> pessoas.listarProprietarios().forEach(p -> out.println(resumo(p) + " | " + p.getDadosBancarios())),
                () -> out.println("Cadastrado: " + resumo(pessoas.cadastrarProprietario(formProprietario(null)))),
                () -> {
                    int id = in.inteiro("Id", null);
                    Proprietario atual = existe(pessoas.buscarProprietario(id), "Proprietário", id);
                    out.println("Atualizado: " + resumo(pessoas.atualizarProprietario(id, formProprietario(atual))));
                },
                () -> {
                    int id = in.inteiro("Id", null);
                    if (in.confirmar("Remover proprietário " + id + "?")) {
                        pessoas.removerProprietario(id);
                        out.println("Removido.");
                    }
                },
                () -> out.println(pessoas.buscarProprietarioPorCpf(in.texto("CPF", null, true))
                        .map(this::resumo).orElse("Não encontrado.")));
    }

    private Proprietario formProprietario(Proprietario a) {
        DadosPessoa d = formPessoa(a);
        DadosBancarios b = a == null ? null : a.getDadosBancarios();
        DadosBancarios novo = new DadosBancarios(
                in.texto("Banco", b == null ? null : b.getBanco(), true),
                in.texto("Agência", b == null ? null : b.getAgencia(), true),
                in.texto("Conta", b == null ? null : b.getConta(), true),
                in.opcao("Tipo de conta", TipoConta.class, b == null ? null : b.getTipoConta()));
        return new Proprietario(d.nome, d.cpf, d.rg, d.nascimento, d.email, d.telefones, novo);
    }

    // ---------- Inquilinos ----------

    private void menuInquilinos() {
        menu("Inquilinos", new String[]{"Listar", "Cadastrar", "Editar", "Remover", "Buscar por CPF", "Contratos do inquilino"},
                () -> pessoas.listarInquilinos().forEach(i -> out.println(resumo(i)
                        + (contratos.possuiContratoAtivo(i.getId(), LocalDate.now()) ? " | contrato ativo" : ""))),
                () -> out.println("Cadastrado: " + resumo(pessoas.cadastrarInquilino(formInquilino(null)))),
                () -> {
                    int id = in.inteiro("Id", null);
                    Inquilino atual = existe(pessoas.buscarInquilino(id), "Inquilino", id);
                    out.println("Atualizado: " + resumo(pessoas.atualizarInquilino(id, formInquilino(atual))));
                },
                () -> {
                    int id = in.inteiro("Id", null);
                    if (in.confirmar("Remover inquilino " + id + "?")) {
                        pessoas.removerInquilino(id);
                        out.println("Removido.");
                    }
                },
                () -> out.println(pessoas.buscarInquilinoPorCpf(in.texto("CPF", null, true))
                        .map(this::resumo).orElse("Não encontrado.")),
                () -> contratos.getContratosDoInquilino(in.inteiro("Id do inquilino", null))
                        .forEach(c -> out.println(resumo(c))));
    }

    private Inquilino formInquilino(Inquilino a) {
        DadosPessoa d = formPessoa(a);
        return new Inquilino(d.nome, d.cpf, d.rg, d.nascimento, d.email, d.telefones);
    }

    private record DadosPessoa(String nome, String cpf, String rg, LocalDate nascimento, String email,
                               List<String> telefones) {
    }

    private DadosPessoa formPessoa(Pessoa a) {
        String nome = in.texto("Nome", a == null ? null : a.getNome(), true);
        String cpf = in.texto("CPF", a == null ? null : a.getCpf(), true);
        String rg = in.texto("RG", a == null ? null : a.getRg(), true);
        LocalDate nasc = in.data("Nascimento", a == null ? null : a.getDataNascimento(), true);
        String email = in.texto("E-mail (opcional)", a == null ? null : a.getEmail(), false);
        String tels = in.texto("Telefones separados por ';' (opcional)",
                a == null || a.getTelefones().isEmpty() ? null : String.join(";", a.getTelefones()), false);
        List<String> lista = tels == null ? List.of()
                : Arrays.stream(tels.split(";")).map(String::strip).filter(s -> !s.isEmpty()).toList();
        return new DadosPessoa(nome, cpf, rg, nasc, email, lista);
    }

    // ---------- Imóveis ----------

    private void menuImoveis() {
        menu("Imóveis", new String[]{"Listar todos", "Listar disponíveis", "Listar alugados", "Cadastrar", "Editar", "Remover"},
                () -> imoveis.listar().forEach(i -> out.println(resumo(i))),
                () -> imoveis.listarDisponiveis(LocalDate.now()).forEach(i -> out.println(resumo(i))),
                () -> imoveis.listarAlugados(LocalDate.now()).forEach(i -> out.println(resumo(i) + " | contrato "
                        + imoveis.getContratoAtivo(i.getId(), LocalDate.now()).map(Contrato::getId).orElse(0))),
                () -> out.println("Cadastrado: " + resumo(imoveis.cadastrar(formImovel(null)))),
                () -> {
                    int id = in.inteiro("Id", null);
                    Imovel atual = existe(imoveis.buscar(id), "Imóvel", id);
                    out.println("Atualizado: " + resumo(imoveis.atualizar(id, formImovel(atual))));
                },
                () -> {
                    int id = in.inteiro("Id", null);
                    if (in.confirmar("Remover imóvel " + id + "?")) {
                        imoveis.remover(id);
                        out.println("Removido.");
                    }
                });
    }

    private Imovel formImovel(Imovel a) {
        Endereco e = a == null ? null : a.getEndereco();
        int proprietarioId = in.inteiro("Id do proprietário", a == null ? null : a.getProprietarioId());
        Endereco end = new Endereco(
                in.texto("Rua", e == null ? null : e.getRua(), true),
                in.texto("Número", e == null ? null : e.getNumero(), true),
                in.texto("Bairro", e == null ? null : e.getBairro(), true),
                in.texto("Cidade", e == null ? null : e.getCidade(), true),
                in.texto("UF", e == null ? null : e.getEstado(), true));
        return new Imovel(end,
                in.inteiro("Quartos", a == null ? null : a.getQuartos()),
                in.inteiro("Banheiros", a == null ? null : a.getBanheiros()),
                in.inteiro("Vagas de garagem", a == null ? null : a.getVagasGaragem()),
                in.inteiro("Andar", a == null ? null : a.getAndar()),
                in.opcao("Padrão", Padrao.class, a == null ? null : a.getPadrao()),
                in.opcao("Tipo", TipoImovel.class, a == null ? null : a.getTipo()),
                in.decimal("Área construída (m²)", a == null ? null : java.math.BigDecimal.valueOf(a.getAreaConstruida())).doubleValue(),
                in.texto("Descrição (opcional)", a == null ? null : a.getDescricao(), false),
                proprietarioId);
    }

    // ---------- Contratos ----------

    private void menuContratos() {
        menu("Contratos", new String[]{"Listar", "Detalhar", "Registrar contrato", "Registrar desocupação"},
                () -> contratos.listar().forEach(c -> out.println(resumo(c))),
                () -> {
                    int id = in.inteiro("Id", null);
                    Contrato c = existe(contratos.buscar(id), "Contrato", id);
                    out.println(resumo(c));
                    out.println("  Índice: " + c.getIndiceReajuste() + " | Multa: " + c.getTipoMulta() + " "
                            + (c.getTipoMulta() == TipoMulta.PERCENTUAL ? c.getValorMulta() + "%" : Formato.moeda(c.getValorMulta())));
                    faturamento.listar(id, null, false).forEach(f -> out.println("  " + resumo(f)));
                },
                () -> {
                    Contrato c = new Contrato(
                            in.inteiro("Id do imóvel", null),
                            in.inteiro("Id do inquilino", null),
                            in.decimal("Valor mensal", null),
                            in.data("Data de início", null, true),
                            in.inteiro("Duração (meses)", null),
                            in.opcao("Índice de reajuste", IndiceReajuste.class, null),
                            in.opcao("Tipo de multa", TipoMulta.class, null),
                            in.decimal("Valor da multa (R$ ou %)", null));
                    out.println("Registrado: " + resumo(contratos.registrar(c)));
                },
                () -> {
                    int id = in.inteiro("Id do contrato", null);
                    LocalDate data = in.data("Data de desocupação", LocalDate.now(), true);
                    ContratoService.ResultadoDesocupacao r = contratos.registrarDesocupacao(id, data);
                    out.println("Desocupação registrada.");
                    if (r.contrato().saiuAntesDoPrazo()) {
                        out.println("Saída antes do prazo. Multa rescisória: " + Formato.moeda(r.multa()));
                    }
                    if (r.faturasCanceladas() > 0) {
                        out.println("Faturas em aberto posteriores removidas: " + r.faturasCanceladas());
                    }
                });
    }

    // ---------- Faturas ----------

    private void menuFaturas() {
        menu("Faturas", new String[]{"Gerar faturas", "Registrar recebimento", "Listar faturas", "Listar em aberto"},
                () -> {
                    YearMonth comp = in.competencia("Competência", YearMonth.now());
                    if (in.confirmar("Gerar para todos os contratos vigentes?")) {
                        List<Fatura> geradas = faturamento.gerarFaturas(comp);
                        geradas.forEach(f -> out.println(resumo(f)));
                        out.println(geradas.size() + " fatura(s) gerada(s).");
                    } else {
                        out.println(resumo(faturamento.gerarFatura(comp, in.inteiro("Id do contrato", null))));
                    }
                },
                () -> {
                    int id = in.inteiro("Id da fatura", null);
                    Fatura f = existe(faturamento.buscar(id), "Fatura", id);
                    out.println(resumo(f));
                    Recebimento r = new Recebimento(
                            in.data("Data do pagamento", LocalDate.now(), true),
                            in.decimal("Valor pago", f.getValorTotal()),
                            in.opcao("Forma de pagamento", FormaPagamento.class, null));
                    out.println("Quitada: " + resumo(faturamento.registrarRecebimento(id, r)));
                },
                () -> {
                    String contrato = in.texto("Id do contrato (vazio = todos)", null, false);
                    String comp = in.texto("Competência mm/aaaa (vazio = todas)", null, false);
                    listarFaturas(contrato, comp, false);
                },
                () -> faturamento.listar(null, null, true).forEach(f -> out.println(resumo(f))));
    }

    private void listarFaturas(String contrato, String comp, boolean emAberto) {
        Integer contratoId;
        YearMonth competencia;
        try {
            contratoId = contrato == null ? null : Integer.valueOf(contrato);
            competencia = comp == null ? null : YearMonth.parse(comp, Entrada.COMPETENCIA);
        } catch (RuntimeException e) {
            throw new RegraNegocioException("Filtro inválido");
        }
        faturamento.listar(contratoId, competencia, emAberto).forEach(f -> out.println(resumo(f)));
    }

    // ---------- formatação ----------

    private static <T> T existe(Optional<T> o, String entidade, int id) {
        return o.orElseThrow(() -> new RegraNegocioException(entidade + " não encontrado: " + id));
    }

    private String resumo(Pessoa p) {
        return "#" + p.getId() + " " + p.getNome() + " | CPF " + Formato.cpf(p.getCpf()) + " | RG " + p.getRg()
                + (p.getTelefones().isEmpty() ? "" : " | tel " + String.join(", ", p.getTelefones()));
    }

    private String resumo(Imovel i) {
        return "#" + i.getId() + " " + i.getTipo() + "/" + i.getPadrao() + " | " + i.getEndereco() + " | "
                + i.getQuartos() + "q " + i.getBanheiros() + "b " + i.getVagasGaragem() + "v | "
                + i.getAreaConstruida() + " m² | proprietário #" + i.getProprietarioId();
    }

    private String resumo(Contrato c) {
        return "#" + c.getId() + " imóvel #" + c.getImovelId() + " | inquilino #" + c.getInquilinoId() + " | "
                + Formato.moeda(c.getValorMensal()) + "/mês | " + Formato.data(c.getDataInicio()) + " a "
                + Formato.data(c.getDataFimPrevista())
                + (c.getDataDesocupacao() == null ? "" : " | desocupado em " + Formato.data(c.getDataDesocupacao()));
    }

    private String resumo(Fatura f) {
        return "#" + f.getId() + " contrato #" + f.getContratoId() + " | " + Formato.competencia(f.getCompetencia())
                + " | venc. " + Formato.data(f.getDataVencimento()) + " | " + Formato.moeda(f.getValorTotal()) + " | "
                + (f.estaPaga() ? "PAGA em " + Formato.data(f.getRecebimento().getDataPagamento())
                + " (" + f.getRecebimento().getFormaPagamento() + ")" : "EM ABERTO");
    }
}
