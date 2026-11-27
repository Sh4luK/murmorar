package br.com.murmorar.ui;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Locale;

final class Formato {

    private static final Locale PT_BR = Locale.forLanguageTag("pt-BR");

    private Formato() {
    }

    static String moeda(BigDecimal v) {
        return v == null ? "-" : NumberFormat.getCurrencyInstance(PT_BR).format(v);
    }

    static String data(LocalDate d) {
        return d == null ? "-" : Entrada.DATA.format(d);
    }

    static String competencia(YearMonth c) {
        return Entrada.COMPETENCIA.format(c);
    }

    static String cpf(String d) {
        return d.substring(0, 3) + "." + d.substring(3, 6) + "." + d.substring(6, 9) + "-" + d.substring(9);
    }
}
