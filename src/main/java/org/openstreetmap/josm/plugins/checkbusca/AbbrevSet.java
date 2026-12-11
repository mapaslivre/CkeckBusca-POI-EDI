// SPDX-License-Identifier: GPL-2.0-or-later
// Copyright (C) 2026 Raphael de Assis <raphael@umbraosm.com.br>
// Plugin checkBusca-Poi-Edi para o JOSM. Veja o arquivo LICENSE.
package org.openstreetmap.josm.plugins.checkbusca;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Pattern;

/** Lista de abreviações de nomes de vias do português do Brasil (sem dependência do JOSM). */
public final class AbbrevSet {

    private static final Pattern ROMAN = Pattern.compile(
            "^(I|II|III|IV|V|VI|VII|VIII|IX|X|XI|XII|XIII|XIV|XV|XVI|XVII|XVIII|XIX|XX|XXI|XXII|XXIII)$");

    private static final AbbrevSet BRAZIL = portuguese();

    /** Abreviação (minúscula, sem ponto) -> forma completa. */
    private final Map<String, String> map = new TreeMap<>();
    /** Abreviações de tipo de via, que valem mesmo sem ponto se forem a 1ª palavra. */
    private final Set<String> streetTypes = new HashSet<>();
    private final Set<String> particles = new HashSet<>();

    private AbbrevSet(String... particles) {
        this.particles.addAll(Arrays.asList(particles));
    }

    /** Lista padrão do Brasil. */
    public static AbbrevSet brazil() {
        return BRAZIL;
    }

    private void put(String abbr, String full, boolean streetType) {
        String key = abbr.trim().toLowerCase(Locale.ROOT);
        map.put(key, full.trim());
        if (streetType) {
            streetTypes.add(key);
        }
    }

    /** Expande abreviações conhecidas ("R. Dr. Silva" -> "Rua Doutor Silva"). Devolve o mesmo texto se nada mudar. */
    public String expand(String name) {
        String[] t = name.split(" ", -1);
        boolean changed = false;
        for (int i = 0; i < t.length; i++) {
            String tok = t[i];
            boolean dot = tok.endsWith(".");
            String core = dot ? tok.substring(0, tok.length() - 1) : tok;
            if (core.isEmpty()) {
                continue;
            }
            String key = core.toLowerCase(Locale.ROOT);
            String rep = map.get(key);
            if (rep == null) {
                continue;
            }
            if (!dot && !(i == 0 && streetTypes.contains(key))) {
                continue;
            }
            t[i] = rep;
            changed = true;
        }
        return changed ? String.join(" ", t) : name;
    }

    public boolean hasAbbreviation(String name) {
        return !expand(name).equals(name);
    }

    /** "Title Case" com partículas em minúscula e numerais romanos/códigos (BR-101) preservados. */
    public String toTitleCase(String s) {
        String[] tokens = s.split(" ", -1);
        for (int i = 0; i < tokens.length; i++) {
            String tok = tokens[i];
            if (tok.isEmpty() || containsDigit(tok)) {
                continue;
            }
            String lower = tok.toLowerCase(Locale.ROOT);
            if (i > 0 && particles.contains(lower)) {
                tokens[i] = lower;
            } else if (ROMAN.matcher(tok).matches()) {
                tokens[i] = tok;
            } else {
                tokens[i] = capitalizeSegments(lower);
            }
        }
        return String.join(" ", tokens);
    }

    /** Sugestão: normaliza espaços, ajusta caixa alta e expande abreviações. */
    public String clean(String name) {
        String s = name.trim().replaceAll("\\s+", " ");
        if (NameRules.isAllUpper(s)) {
            s = toTitleCase(s);
        }
        return expand(s);
    }

    /** Pré-filtro Overpass (regex, usar com ",i"). */
    public String overpassRegex() {
        List<String> types = new ArrayList<>();
        List<String> others = new ArrayList<>();
        for (String k : map.keySet()) {
            (streetTypes.contains(k) ? types : others).add(escapeRegex(k));
        }
        StringBuilder sb = new StringBuilder();
        if (!types.isEmpty()) {
            sb.append("^(").append(String.join("|", types)).append(")[.]? ");
        }
        if (!others.isEmpty()) {
            if (sb.length() > 0) {
                sb.append('|');
            }
            sb.append(" (").append(String.join("|", others)).append(")[.] ");
        }
        return sb.toString();
    }

    private static AbbrevSet portuguese() {
        AbbrevSet a = new AbbrevSet("de", "da", "do", "das", "dos", "e", "du", "del", "di");
        for (String[] e : new String[][] {
            {"r", "Rua"}, {"av", "Avenida"}, {"trav", "Travessa"}, {"tv", "Travessa"}, {"al", "Alameda"},
            {"pç", "Praça"}, {"pc", "Praça"}, {"pça", "Praça"}, {"est", "Estrada"}, {"estr", "Estrada"},
            {"rod", "Rodovia"}, {"lg", "Largo"}, {"bec", "Beco"}, {"vl", "Viela"}}) {
            a.put(e[0], e[1], true);
        }
        for (String[] e : new String[][] {
            {"dr", "Doutor"}, {"dra", "Doutora"}, {"prof", "Professor"}, {"profa", "Professora"},
            {"eng", "Engenheiro"}, {"cel", "Coronel"}, {"gen", "General"}, {"cap", "Capitão"},
            {"pres", "Presidente"}, {"sen", "Senador"}, {"dep", "Deputado"}, {"ten", "Tenente"},
            {"mal", "Marechal"}, {"pe", "Padre"}, {"fr", "Frei"}, {"sto", "Santo"}, {"sta", "Santa"},
            {"cons", "Conselheiro"}, {"des", "Desembargador"}, {"min", "Ministro"}, {"vig", "Vigário"},
            {"cmte", "Comandante"}, {"alm", "Almirante"}, {"brig", "Brigadeiro"}, {"mons", "Monsenhor"},
            {"gov", "Governador"}}) {
            a.put(e[0], e[1], false);
        }
        return a;
    }

    private static boolean containsDigit(String s) {
        for (int i = 0; i < s.length(); i++) {
            if (Character.isDigit(s.charAt(i))) {
                return true;
            }
        }
        return false;
    }

    private static String capitalizeSegments(String lower) {
        StringBuilder sb = new StringBuilder(lower.length());
        boolean upperNext = true;
        for (int i = 0; i < lower.length(); ) {
            int cp = lower.codePointAt(i);
            i += Character.charCount(cp);
            if (upperNext && Character.isLetter(cp)) {
                sb.appendCodePoint(Character.toUpperCase(cp));
                upperNext = false;
            } else {
                sb.appendCodePoint(cp);
                if (cp == '-' || cp == '\'' || cp == '’') {
                    upperNext = true;
                } else if (Character.isLetterOrDigit(cp)) {
                    upperNext = false;
                }
            }
        }
        return sb.toString();
    }

    private static String escapeRegex(String s) {
        return s.replaceAll("([\\\\.^$|?*+()\\[\\]{}])", "\\\\$1");
    }
}
