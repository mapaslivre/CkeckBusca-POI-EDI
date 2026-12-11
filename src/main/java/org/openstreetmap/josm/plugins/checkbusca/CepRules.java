// SPDX-License-Identifier: GPL-2.0-or-later
// Copyright (C) 2026 Raphael de Assis <raphael@umbraosm.com.br>
// Plugin checkBusca-Poi-Edi para o JOSM. Veja o arquivo LICENSE.
package org.openstreetmap.josm.plugins.checkbusca;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** Regras do CEP brasileiro: o padrão é XXXXX-XXX (8 dígitos, hífen depois do quinto). Sem dependência do JOSM. */
public final class CepRules {

    public static final String KEY = "addr:postcode";
    private static final Pattern OK = Pattern.compile("^[0-9]{5}-[0-9]{3}$");
    private static final Pattern ONLY_DIGITS = Pattern.compile("^[0-9]+$");
    private static final Pattern PREFIX = Pattern.compile("^(?i)cep[:.\\s-]*");
    private static final Pattern NOT_SEPARATOR = Pattern.compile("[^0-9 .\\-–—_/]");

    private CepRules() {
    }

    /** Verifica um valor de addr:postcode; devolve null se já está no padrão. */
    public static AddrVerdict classify(String raw) {
        if (raw == null) {
            return null;
        }
        String value = raw.trim();
        if (value.isEmpty()) {
            return null;
        }
        List<String> fixed = new ArrayList<>();
        AddrKind kind = null;
        String note = null;
        boolean fixable = true;
        for (String part : value.split(";", -1)) {
            String p = part.trim();
            if (OK.matcher(p).matches()) {
                fixed.add(p);
                continue;
            }
            String body = PREFIX.matcher(p).replaceFirst("");
            String digits = body.replaceAll("[^0-9]", "");
            AddrKind k;
            String n = null;
            String out = null;
            if (NOT_SEPARATOR.matcher(body).find() || body.isEmpty()) {
                k = AddrKind.CEP_INVALID;
                n = "contém texto/caracteres que não são parte de um CEP";
            } else if (digits.length() == 8) {
                k = ONLY_DIGITS.matcher(p).matches() ? AddrKind.CEP_NO_HYPHEN : AddrKind.CEP_SEPARATOR;
                out = digits.substring(0, 5) + "-" + digits.substring(5);
            } else if (digits.length() == 7) {
                k = AddrKind.CEP_SEVEN;
                out = "0" + digits.substring(0, 4) + "-" + digits.substring(4);
                n = "7 dígitos: provável zero à esquerda perdido (confira o CEP)";
            } else {
                k = AddrKind.CEP_INVALID;
                n = digits.length() + " dígitos (o CEP tem 8)";
            }
            if (kind == null) {
                kind = k;
                note = n;
            }
            if (out == null) {
                fixable = false;
                fixed.add(p);
            } else {
                fixed.add(out);
            }
        }
        if (kind == null) {
            return null;
        }
        return new AddrVerdict(kind, KEY, value, fixable ? String.join(";", fixed) : null, note);
    }
}
