package br.com.murmorar.service;

import br.com.murmorar.model.RegraNegocioException;

import java.time.LocalDate;
import java.time.Period;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

public final class Validador {

    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final Set<String> UFS = Set.of("AC", "AL", "AP", "AM", "BA", "CE", "DF", "ES", "GO", "MA", "MT",
            "MS", "MG", "PA", "PB", "PR", "PE", "PI", "RJ", "RN", "RS", "RO", "RR", "SC", "SP", "SE", "TO");

    private Validador() {
    }

    public static String obrigatorio(String valor, String campo) {
        if (valor == null || valor.isBlank()) {
            throw new RegraNegocioException(campo + " é obrigatório");
        }
        return valor.strip();
    }

    /** Retorna o CPF somente com dígitos, validando os dígitos verificadores. */
    public static String cpf(String valor) {
        String d = valor == null ? "" : valor.replaceAll("\\D", "");
        if (d.length() != 11 || d.chars().distinct().count() == 1) {
            throw new RegraNegocioException("CPF inválido: " + valor);
        }
        for (int pos = 9; pos <= 10; pos++) {
            int soma = 0;
            for (int i = 0; i < pos; i++) {
                soma += (d.charAt(i) - '0') * (pos + 1 - i);
            }
            int dv = (soma * 10) % 11 % 10;
            if (dv != d.charAt(pos) - '0') {
                throw new RegraNegocioException("CPF inválido: " + valor);
            }
        }
        return d;
    }

    /** RG não tem formato nacional único: normaliza para alfanumérico maiúsculo. */
    public static String rg(String valor) {
        String n = valor == null ? "" : valor.replaceAll("[^0-9A-Za-z]", "").toUpperCase(Locale.ROOT);
        if (n.length() < 5 || n.length() > 14) {
            throw new RegraNegocioException("RG inválido: " + valor);
        }
        return n;
    }

    public static String email(String valor) {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        String e = valor.strip().toLowerCase(Locale.ROOT);
        if (!EMAIL.matcher(e).matches()) {
            throw new RegraNegocioException("E-mail inválido: " + valor);
        }
        return e;
    }

    public static void maiorDeIdade(LocalDate nascimento) {
        if (nascimento == null) {
            throw new RegraNegocioException("Data de nascimento é obrigatória");
        }
        if (Period.between(nascimento, LocalDate.now()).getYears() < 18) {
            throw new RegraNegocioException("Pessoa deve ser maior de 18 anos");
        }
    }

    public static String uf(String valor) {
        String uf = obrigatorio(valor, "Estado").toUpperCase(Locale.ROOT);
        if (!UFS.contains(uf)) {
            throw new RegraNegocioException("UF inválida: " + valor);
        }
        return uf;
    }

    public static void naoNegativo(int valor, String campo) {
        if (valor < 0) {
            throw new RegraNegocioException(campo + " não pode ser negativo");
        }
    }
}
