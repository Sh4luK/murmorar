package br.com.murmorar;

import br.com.murmorar.persistence.JsonStore;
import br.com.murmorar.service.CadastroPessoas;
import br.com.murmorar.service.ContratoService;
import br.com.murmorar.service.ImovelService;
import br.com.murmorar.service.ServicoFaturamento;
import br.com.murmorar.ui.ConsoleApp;

import java.nio.charset.Charset;
import java.nio.file.Path;
import java.util.Scanner;

public final class App {

    private App() {
    }

    public static void main(String[] args) {
        Path arquivo = Path.of(args.length > 0 ? args[0] : System.getProperty("murmorar.db", "data/murmorar.json"));
        try (JsonStore store = new JsonStore(arquivo)) {
            System.out.println("Banco: " + store.getArquivo());
            new ConsoleApp(
                    new CadastroPessoas(store),
                    new ImovelService(store),
                    new ContratoService(store),
                    new ServicoFaturamento(store),
                    new Scanner(System.in, Charset.defaultCharset()),
                    System.out).executar();
        } catch (Exception e) {
            System.err.println("Falha: " + e.getMessage());
            System.exit(1);
        }
    }
}
