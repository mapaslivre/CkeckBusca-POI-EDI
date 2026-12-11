// SPDX-License-Identifier: GPL-2.0-or-later
// Copyright (C) 2026 Raphael de Assis <raphael@umbraosm.com.br>
// Plugin checkBusca-Poi-Edi para o JOSM. Veja o arquivo LICENSE.
package org.openstreetmap.josm.plugins.checkbusca;

import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * Erros de digitação comuns em nomes de vias (palavras de tipo/título e acentos esquecidos).
 * Lista curta e conservadora: só troca palavras inteiras conhecidas. Sem dependência do JOSM.
 */
public final class TypoRules {

    /** Palavra errada (minúscula) -> correta (minúscula). */
    private static final Map<String, String> TYPOS = new TreeMap<>();
    /** Palavras que também são palavras reais: só valem na 2ª ou 3ª posição do nome ("Rua Perfeito Silva"). */
    private static final Map<String, String> CONTEXT_ONLY = new TreeMap<>();

    static {
        String[][] pairs = {
            {"avnida", "avenida"}, {"avenia", "avenida"}, {"avemida", "avenida"}, {"avennida", "avenida"},
            {"avenda", "avenida"}, {"avanida", "avenida"}, {"rúa", "rua"}, {"travesa", "travessa"},
            {"traversa", "travessa"}, {"trvessa", "travessa"}, {"alamenda", "alameda"}, {"alamda", "alameda"},
            {"rodovea", "rodovia"}, {"rodvia", "rodovia"}, {"extrada", "estrada"}, {"estada", "estrada"},
            {"estrda", "estrada"}, {"dotor", "doutor"}, {"doutôr", "doutor"}, {"dotora", "doutora"},
            {"prefeto", "prefeito"}, {"prefito", "prefeito"}, {"prefeitto", "prefeito"},
            {"profesor", "professor"}, {"proffesor", "professor"}, {"profesora", "professora"},
            {"governandor", "governador"}, {"guvernador", "governador"}, {"presidênte", "presidente"},
            {"prezidente", "presidente"}, {"presidnte", "presidente"}, {"coronél", "coronel"},
            {"cornel", "coronel"}, {"coronnel", "coronel"}, {"engenhero", "engenheiro"},
            {"enginheiro", "engenheiro"}, {"vereado", "vereador"}, {"deputdo", "deputado"},
            {"diputado", "deputado"}, {"sinador", "senador"}, {"tenete", "tenente"}, {"tenentte", "tenente"},
            // acentos esquecidos
            {"sao", "são"}, {"joao", "joão"}, {"jose", "josé"}, {"conceicao", "conceição"},
            {"libertacao", "libertação"}, {"independencia", "independência"}, {"republica", "república"},
            {"uniao", "união"}, {"sebastiao", "sebastião"}, {"fatima", "fátima"}, {"esperanca", "esperança"},
            {"alianca", "aliança"}, {"lembranca", "lembrança"}, {"gloria", "glória"}, {"vitoria", "vitória"},
            {"agua", "água"}, {"barao", "barão"}, {"irmao", "irmão"}, {"capitao", "capitão"},
        };
        for (String[] p : pairs) {
            TYPOS.put(p[0], p[1]);
        }
        CONTEXT_ONLY.put("perfeito", "prefeito");
        CONTEXT_ONLY.put("doutro", "doutor");
    }

    private static final String TYPES = "rua|avenida|travessa|alameda|estrada|rodovia|via|viela|beco|praça|largo";

    private TypoRules() {
    }

    /** Nome corrigido, ou null se não há erro conhecido. */
    public static String fix(String name) {
        if (name == null) {
            return null;
        }
        String[] tokens = name.trim().split(" ", -1);
        boolean changed = false;
        for (int i = 0; i < tokens.length; i++) {
            String tok = tokens[i];
            String tail = "";
            while (!tok.isEmpty() && ".,;".indexOf(tok.charAt(tok.length() - 1)) >= 0) {
                tail = tok.charAt(tok.length() - 1) + tail;
                tok = tok.substring(0, tok.length() - 1);
            }
            if (tok.isEmpty()) {
                continue;
            }
            String key = tok.toLowerCase(Locale.ROOT);
            String rep = TYPOS.get(key);
            if (rep == null && (i == 1 || i == 2)) {
                rep = CONTEXT_ONLY.get(key);
            }
            if (rep == null) {
                continue;
            }
            boolean allUpper = tok.length() > 1 && tok.equals(tok.toUpperCase(Locale.ROOT));
            String out = allUpper ? rep.toUpperCase(Locale.ROOT)
                    : Character.isUpperCase(tok.charAt(0)) ? rep.substring(0, 1).toUpperCase(Locale.ROOT) + rep.substring(1)
                    : rep;
            tokens[i] = out + tail;
            changed = true;
        }
        return changed ? String.join(" ", tokens) : null;
    }

    /** Expressão do Overpass (sempre com ",i") que pré-seleciona nomes com alguma palavra da lista. */
    public static String overpassRegex() {
        StringBuilder sb = new StringBuilder("(^| )(");
        boolean first = true;
        for (String k : TYPOS.keySet()) {
            sb.append(first ? "" : "|").append(k);
            first = false;
        }
        for (String k : CONTEXT_ONLY.keySet()) {
            sb.append('|').append(k);
        }
        return sb.append(")([ .,;]|$)").toString();
    }

    static String types() {
        return TYPES;
    }
}
