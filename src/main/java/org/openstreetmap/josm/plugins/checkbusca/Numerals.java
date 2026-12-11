// SPDX-License-Identifier: GPL-2.0-or-later
// Copyright (C) 2026 Raphael de Assis <raphael@umbraosm.com.br>
// Plugin checkBusca-Poi-Edi para o JOSM. Veja o arquivo LICENSE.
package org.openstreetmap.josm.plugins.checkbusca;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Números por extenso em português do Brasil e a regra "Rua 10" -> "Rua Dez". Sem dependência do JOSM. */
public final class Numerals {

    private static final String[] UNITS = {"", "um", "dois", "três", "quatro", "cinco", "seis", "sete", "oito", "nove"};
    private static final String[] TEENS = {"dez", "onze", "doze", "treze", "quatorze", "quinze", "dezesseis",
        "dezessete", "dezoito", "dezenove"};
    private static final String[] TENS = {"", "", "vinte", "trinta", "quarenta", "cinquenta", "sessenta", "setenta",
        "oitenta", "noventa"};
    private static final String[] HUNDREDS = {"", "cento", "duzentos", "trezentos", "quatrocentos", "quinhentos",
        "seiscentos", "setecentos", "oitocentos", "novecentos"};

    /** Tipos de via que aceitam o número como nome ("Rua 10"). */
    private static final String TYPES =
            "rua|avenida|travessa|alameda|beco|viela|pra[cç]a|largo|estrada|via|caminho|passagem|servid[aã]o|ladeira";

    private static final Pattern STREET_NUMBER = Pattern.compile(
            "^(" + TYPES + ")\\s+([1-9][0-9]{0,2})(?=\\s|$)(.*)$", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final Pattern FIRST_OF = Pattern.compile(
            "^(" + TYPES + ")\\s+1[º°o]\\s+(de\\s.*)$", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final Pattern PURE_NUMBER = Pattern.compile("^[1-9][0-9]{0,2}$");

    private Numerals() {
    }

    /** 1..999 por extenso, em minúsculas ("21" -> "vinte e um"); null fora da faixa. */
    public static String words(int n) {
        if (n < 1 || n > 999) {
            return null;
        }
        if (n == 100) {
            return "cem";
        }
        int h = n / 100;
        int rest = n % 100;
        StringBuilder sb = new StringBuilder();
        if (h > 0) {
            sb.append(HUNDREDS[h]);
        }
        if (rest > 0) {
            if (sb.length() > 0) {
                sb.append(" e ");
            }
            if (rest < 10) {
                sb.append(UNITS[rest]);
            } else if (rest < 20) {
                sb.append(TEENS[rest - 10]);
            } else {
                sb.append(TENS[rest / 10]);
                if (rest % 10 > 0) {
                    sb.append(" e ").append(UNITS[rest % 10]);
                }
            }
        }
        return sb.toString();
    }

    /** "vinte e um" -> "Vinte e Um" (primeira letra de cada palavra, menos o "e"). */
    private static String title(String w) {
        StringBuilder sb = new StringBuilder();
        for (String p : w.split(" ")) {
            if (sb.length() > 0) {
                sb.append(' ');
            }
            sb.append("e".equals(p) ? p : p.substring(0, 1).toUpperCase(Locale.ROOT) + p.substring(1));
        }
        return sb.toString();
    }

    /**
     * Sugestão com o número por extenso ("Rua 10" -> "Rua Dez", "Rua 15 de Novembro" -> "Rua Quinze de Novembro",
     * "Rua 1º de Maio" -> "Rua Primeiro de Maio"); null se o nome não tem esse formato.
     */
    public static String spellStreetNumber(String name) {
        if (name == null) {
            return null;
        }
        String n = name.trim().replaceAll("\\s+", " ");
        Matcher f = FIRST_OF.matcher(n);
        if (f.matches()) {
            return f.group(1) + " Primeiro " + f.group(2);
        }
        Matcher m = STREET_NUMBER.matcher(n);
        if (!m.matches()) {
            return null;
        }
        String w = words(Integer.parseInt(m.group(2)));
        if (w == null) {
            return null;
        }
        return m.group(1) + " " + title(w) + m.group(3);
    }

    public static boolean isPureNumber(String token) {
        return PURE_NUMBER.matcher(token).matches();
    }

    /** Minúsculas sem acento (uso interno de outras regras). */
    static String fold(String s) {
        return Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}+", "").toLowerCase(Locale.ROOT);
    }
}
