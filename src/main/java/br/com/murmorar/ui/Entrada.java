package br.com.murmorar.ui;

import java.io.PrintStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.Arrays;
import java.util.Locale;
import java.util.Scanner;

/** Leitura validada do console. Campo vazio mantém o valor atual (quando houver). */
final class Entrada {

    static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/uuuu").withResolverStyle(ResolverStyle.STRICT);
    static final DateTimeFormatter COMPETENCIA = DateTimeFormatter.ofPattern("MM/uuuu").withResolverStyle(ResolverStyle.STRICT);

    static final class FimDaEntrada extends RuntimeException {
    }

    private final Scanner in;
    private final PrintStream out;

    Entrada(Scanner in, PrintStream out) {
        this.in = in;
        this.out = out;
    }

    private String linha(String rotulo, Object atual) {
        out.print(atual == null ? rotulo + ": " : rotulo + " [" + atual + "]: ");
        out.flush();
        if (!in.hasNextLine()) {
            throw new FimDaEntrada();
        }
        return in.nextLine().strip();
    }

    String texto(String rotulo, String atual, boolean obrigatorio) {
        while (true) {
            String v = linha(rotulo, atual);
            if (!v.isEmpty()) {
                return v;
            }
            if (atual != null || !obrigatorio) {
                return atual;
            }
            out.println("  Campo obrigatório.");
        }
    }

    int inteiro(String rotulo, Integer atual) {
        while (true) {
            String v = linha(rotulo, atual);
            if (v.isEmpty() && atual != null) {
                return atual;
            }
            try {
                return Integer.parseInt(v);
            } catch (NumberFormatException e) {
                out.println("  Número inteiro inválido.");
            }
        }
    }

    BigDecimal decimal(String rotulo, BigDecimal atual) {
        while (true) {
            String v = linha(rotulo, atual == null ? null : atual.toPlainString());
            if (v.isEmpty() && atual != null) {
                return atual;
            }
            try {
                return new BigDecimal(v.contains(",") ? v.replace(".", "").replace(',', '.') : v);
            } catch (NumberFormatException e) {
                out.println("  Valor inválido (ex.: 1500,00).");
            }
        }
    }

    LocalDate data(String rotulo, LocalDate atual, boolean obrigatorio) {
        while (true) {
            String v = linha(rotulo + " (dd/mm/aaaa)", atual == null ? null : DATA.format(atual));
            if (v.isEmpty() && (atual != null || !obrigatorio)) {
                return atual;
            }
            try {
                return LocalDate.parse(v, DATA);
            } catch (DateTimeParseException e) {
                out.println("  Data inválida.");
            }
        }
    }

    YearMonth competencia(String rotulo, YearMonth padrao) {
        while (true) {
            String v = linha(rotulo + " (mm/aaaa)", padrao == null ? null : COMPETENCIA.format(padrao));
            if (v.isEmpty() && padrao != null) {
                return padrao;
            }
            try {
                return YearMonth.parse(v, COMPETENCIA);
            } catch (DateTimeParseException e) {
                out.println("  Competência inválida.");
            }
        }
    }

    <E extends Enum<E>> E opcao(String rotulo, Class<E> tipo, E atual) {
        E[] valores = tipo.getEnumConstants();
        StringBuilder sb = new StringBuilder(rotulo).append(" (");
        for (int i = 0; i < valores.length; i++) {
            sb.append(i + 1).append('=').append(valores[i]).append(i < valores.length - 1 ? ", " : ")");
        }
        while (true) {
            String v = linha(sb.toString(), atual);
            if (v.isEmpty() && atual != null) {
                return atual;
            }
            try {
                int n = Integer.parseInt(v);
                if (n >= 1 && n <= valores.length) {
                    return valores[n - 1];
                }
            } catch (NumberFormatException e) {
                String nome = v.toUpperCase(Locale.ROOT);
                var achado = Arrays.stream(valores).filter(x -> x.name().equals(nome)).findFirst();
                if (achado.isPresent()) {
                    return achado.get();
                }
            }
            out.println("  Opção inválida.");
        }
    }

    boolean confirmar(String rotulo) {
        return linha(rotulo + " (s/N)", null).equalsIgnoreCase("s");
    }
}
