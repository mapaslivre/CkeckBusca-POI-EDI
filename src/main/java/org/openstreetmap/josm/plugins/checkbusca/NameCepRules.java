// SPDX-License-Identifier: GPL-2.0-or-later
// Copyright (C) 2026 Raphael de Assis <raphael@umbraosm.com.br>
// Plugin checkBusca-Poi-Edi para o JOSM. Veja o arquivo LICENSE.
package org.openstreetmap.josm.plugins.checkbusca;

import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * CEP escrito dentro do name da via ("Rua das Flores, 50030-220", "Rua A CEP 50030220"): separa o CEP do nome.
 * O CEP vai para a tag addr:postcode no padrão XXXXX-XXX. Sem dependência do JOSM.
 */
public final class NameCepRules {

    public static final String POSTAL_KEY = "addr:postcode";

    /** Com a palavra CEP: aceita 8 dígitos com ou sem pontuação. */
    private static final Pattern WITH_PREFIX = Pattern.compile(
            "(?i)[\\s,;:\\-–(]*\\bCEP(?![A-Za-z])\\s*[:.\\-–]?\\s*([0-9]{2}\\.?[0-9]{3}\\s?[-.]?\\s?[0-9]{3})\\b\\)?");
    /** Sem a palavra CEP: exige o hífen (50030-220, 50.030-220). */
    private static final Pattern WITHOUT_PREFIX = Pattern.compile(
            "[\\s,;:\\-–(]*\\b([0-9]{2}\\.?[0-9]{3}\\s?-\\s?[0-9]{3})\\b\\)?");

    /** 8 dígitos soltos no começo do nome ("47603156 - Rua São Paulo"). */
    private static final Pattern START_PLAIN = Pattern.compile("^\\s*\\(?\\b([0-9]{8})\\b\\)?[\\s,;:\\-–]*");
    /** 8 dígitos soltos no fim do nome, depois de um separador ("Rua São Paulo, 47603156"). */
    private static final Pattern END_PLAIN = Pattern.compile("\\s*[,;:\\-–(]\\s*\\b([0-9]{8})\\b\\)?\\s*$");

    private NameCepRules() {
    }

    private static String format(String raw) {
        String d = raw.replaceAll("[^0-9]", "");
        return d.length() == 8 ? d.substring(0, 5) + "-" + d.substring(5) : null;
    }

    /**
     * Problema "CEP dentro do name": sugestão = nome sem o CEP; extraKey/extraValue = addr:postcode com o CEP no padrão.
     * Devolve null se o name não tem CEP. Sem sugestão se o nome ficaria vazio ou há CEPs diferentes.
     */
    public static AddrVerdict classify(String name, String existingPostalCode) {
        if (name == null || name.trim().isEmpty()) {
            return null;
        }
        String n = name.trim();
        Set<String> ceps = new LinkedHashSet<>();
        String stripped = n;
        for (Pattern p : new Pattern[] {WITH_PREFIX, WITHOUT_PREFIX, START_PLAIN, END_PLAIN}) {
            Matcher m = p.matcher(stripped);
            StringBuffer sb = new StringBuffer();
            while (m.find()) {
                String cep = format(m.group(1));
                if (cep == null) {
                    m.appendReplacement(sb, Matcher.quoteReplacement(m.group()));
                } else {
                    ceps.add(cep);
                    m.appendReplacement(sb, " ");
                }
            }
            m.appendTail(sb);
            stripped = sb.toString();
        }
        if (ceps.isEmpty()) {
            return null;
        }
        String newName = stripped.replaceAll("\\s+", " ").replaceAll("^[\\s,;:\\-–]+|[\\s,;:\\-–]+$", "").trim();
        if (ceps.size() > 1) {
            return new AddrVerdict(AddrKind.NAME_CEP, "name", n, null, "vários CEPs diferentes no nome: " + ceps);
        }
        String cep = ceps.iterator().next();
        String existing = existingPostalCode == null ? "" : existingPostalCode.trim();
        if (newName.isEmpty()) {
            return new AddrVerdict(AddrKind.NAME_CEP, "name", n, null, "o name é só o CEP (" + cep + "): falta o nome");
        }
        // addr:postcode já existente com os mesmos dígitos (ex.: 47603156) não é conflito: será gravado no padrão
        if (!existing.isEmpty() && !digits(existing).equals(digits(cep))) {
            return new AddrVerdict(AddrKind.NAME_CEP, "name", n, null,
                    "já existe addr:postcode=" + existing + " diferente do CEP do nome (" + cep + "): resolva manualmente");
        }
        String note = existing.isEmpty() ? "CEP " + cep + " irá para addr:postcode (a tag será criada)"
                : existing.equals(cep) ? "addr:postcode=" + cep + " já existe" : "addr:postcode=" + existing + " será gravado como " + cep;
        return new AddrVerdict(AddrKind.NAME_CEP, "name", n, newName, note, false, POSTAL_KEY, cep);
    }

    /** Só os dígitos de um CEP (para comparar 47603156 com 47603-156). */
    static String digits(String s) {
        return s == null ? "" : s.replaceAll("[^0-9]", "");
    }

    static String lower(String s) {
        return s.toLowerCase(Locale.ROOT);
    }
}
