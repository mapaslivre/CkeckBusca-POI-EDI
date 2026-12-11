// SPDX-License-Identifier: GPL-2.0-or-later
// Copyright (C) 2026 Raphael de Assis <raphael@umbraosm.com.br>
// Plugin checkBusca-Poi-Edi para o JOSM. Veja o arquivo LICENSE.
package org.openstreetmap.josm.plugins.checkbusca;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Regras de qualidade de endereço (addr:*), telefone, site e nome de POI no Brasil. Sem dependência do JOSM. */
public final class AddrRules {

    /** Tags lidas do Overpass, na ordem das colunas do CSV. */
    public static final String[] TAGS = {
        "addr:street", "addr:housenumber", "addr:city", "addr:state", "addr:postcode", "name",
        "phone", "contact:phone", "mobile", "contact:mobile", "website", "contact:website"};

    public static final String[] UFS = {
        "AC", "AL", "AP", "AM", "BA", "CE", "DF", "ES", "GO", "MA", "MT", "MS", "MG", "PA",
        "PB", "PR", "PE", "PI", "RJ", "RN", "RS", "RO", "RR", "SC", "SP", "SE", "TO"};

    private static final AbbrevSet ABBREV = AbbrevSet.brazil();
    private static final Set<String> UF_SET = new HashSet<>(Arrays.asList(UFS));
    private static final Map<String, String> STATE_NAMES = new LinkedHashMap<>();

    static {
        String[][] pairs = {{"acre", "AC"}, {"alagoas", "AL"}, {"amapa", "AP"}, {"amazonas", "AM"}, {"bahia", "BA"},
            {"ceara", "CE"}, {"distrito federal", "DF"}, {"espirito santo", "ES"}, {"goias", "GO"},
            {"maranhao", "MA"}, {"mato grosso", "MT"}, {"mato grosso do sul", "MS"}, {"minas gerais", "MG"},
            {"para", "PA"}, {"paraiba", "PB"}, {"parana", "PR"}, {"pernambuco", "PE"}, {"piaui", "PI"},
            {"rio de janeiro", "RJ"}, {"rio grande do norte", "RN"}, {"rio grande do sul", "RS"},
            {"rondonia", "RO"}, {"roraima", "RR"}, {"santa catarina", "SC"}, {"sao paulo", "SP"},
            {"sergipe", "SE"}, {"tocantins", "TO"}};
        for (String[] p : pairs) {
            STATE_NAMES.put(p[0], p[1]);
        }
        if (STATE_NAMES.size() != 27) {
            throw new IllegalStateException("tabela de estados");
        }
    }

    private static final Pattern PHONE_OK = Pattern.compile("^\\+55 [1-9][0-9] (9[0-9]{4}|[2-5][0-9]{3})-[0-9]{4}$");
    private static final Pattern HN_OK = Pattern.compile("^[0-9]+([A-Za-z]|-[0-9A-Za-z]+|/[0-9]+)?$");
    private static final Pattern HN_SN = Pattern.compile("^(s ?/ ?n[º°o]?|s\\.? ?n\\.?|sn|sem (numero|n[º°o]?)|sem numeracao)$");
    private static final Pattern HN_PREFIX = Pattern.compile("^(n[º°o.]?|no\\.?|numero|num\\.?)\\s*[:.]?\\s*([0-9]+[A-Za-z]?)$");
    private static final Pattern DOMAIN = Pattern.compile("^[A-Za-z0-9][A-Za-z0-9.-]*\\.[A-Za-z]{2,}(/\\S*)?$");

    private AddrRules() {
    }

    private static String fold(String s) {
        return Normalizer.normalize(s.trim(), Normalizer.Form.NFD).replaceAll("\\p{M}+", "")
                .toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
    }

    private static String nz(String s) {
        return s == null || s.trim().isEmpty() ? null : s;
    }

    /** Todos os problemas de uma feição, a partir das tags (chaves de {@link #TAGS}); lista vazia se está OK. */
    public static List<AddrVerdict> classifyAll(Map<String, String> tags) {
        List<AddrVerdict> out = new ArrayList<>();
        // espaços sobrando (name, addr:street, addr:housenumber, addr:city)
        for (String k : new String[] {"name", "addr:street", "addr:housenumber", "addr:city"}) {
            String v = nz(tags.get(k));
            if (v != null && "addr:housenumber".equals(k) && HN_SN.matcher(fold(v)).matches()) {
                continue; // s/n: tratado na regra do número (vira nohousenumber=yes)
            }
            if (v != null && !v.equals(v.trim().replaceAll("\\s+", " "))) {
                out.add(new AddrVerdict(AddrKind.WHITESPACE, k, v, v.trim().replaceAll("\\s+", " "),
                        "espaços no início, no fim ou duplicados"));
            }
        }
        String street = nz(tags.get("addr:street"));
        if (street != null) {
            AddrVerdict split = streetSplit(street, tags);
            if (split != null) {
                out.add(split);
            } else {
                street(out, street.trim().replaceAll("\\s+", " "), street);
            }
        }
        String hn = nz(tags.get("addr:housenumber"));
        if (hn != null) {
            housenumber(out, hn);
        }
        String city = nz(tags.get("addr:city"));
        if (city != null && NameRules.isAllUpper(city.trim())) {
            out.add(new AddrVerdict(AddrKind.CITY_UPPER, "addr:city", city, ABBREV.toTitleCase(city.trim()), null));
        }
        String state = nz(tags.get("addr:state"));
        if (state != null) {
            AddrVerdict v = state(state);
            if (v != null) {
                out.add(v);
            }
        }
        String cep = nz(tags.get("addr:postcode"));
        if (cep != null) {
            AddrVerdict v = CepRules.classify(cep);
            if (v != null) {
                out.add(v);
            }
        }
        String name = nz(tags.get("name"));
        if (name != null) {
            AddrVerdict nc = NameCepRules.classify(name, tags.get("addr:postcode"));
            if (nc != null) {
                out.add(nc);
            }
        }
        if (name != null && NameRules.isAllUpper(name.trim()) && name.trim().contains(" ")) {
            out.add(new AddrVerdict(AddrKind.NAME_UPPER, "name", name, ABBREV.toTitleCase(name.trim()),
                    "revise siglas (ex.: LTDA, SA) e marcas depois de aplicar"));
        }
        for (String k : new String[] {"phone", "contact:phone", "mobile", "contact:mobile"}) {
            String v = nz(tags.get(k));
            if (v != null) {
                AddrVerdict pv = phone(k, v);
                if (pv != null) {
                    out.add(pv);
                }
            }
        }
        for (String k : new String[] {"website", "contact:website"}) {
            String v = nz(tags.get(k));
            if (v != null) {
                AddrVerdict wv = website(k, v);
                if (wv != null) {
                    out.add(wv);
                }
            }
        }
        out.sort((x, y) -> Integer.compare(x.kind.ordinal(), y.kind.ordinal()));
        return out;
    }

    /** Objeto com número mas sem rua (a consulta já garante que também não tem addr:place). */
    public static AddrVerdict noStreet(Map<String, String> tags) {
        String hn = nz(tags.get("addr:housenumber"));
        if (hn == null || nz(tags.get("addr:street")) != null) {
            return null;
        }
        return new AddrVerdict(AddrKind.NO_STREET, "addr:street", "", null,
                "tem addr:housenumber=" + hn.trim() + " mas não tem addr:street nem addr:place");
    }

    // ------------------------------------------------------------------ addr:street

    private static final Pattern STREET_NUM_REST = Pattern.compile(
            "^(.*?[^,\\s])\\s*,\\s*([0-9]{1,5}[A-Za-z]?)(?:[\\s,;/\\-–—]+(.*))?$");

    /**
     * "Rua João Amaro Ferreira, 222 Cohab Massangano": o que vem depois da vírgula é o número; o texto depois do
     * número é tratado como bairro (addr:suburb). O mapeador confirma na revisão.
     */
    static AddrVerdict streetSplit(String original, Map<String, String> tags) {
        String s = original.trim().replaceAll("\\s+", " ");
        Matcher m = STREET_NUM_REST.matcher(s);
        if (!m.matches()) {
            return null;
        }
        String streetPart = ABBREV.clean(m.group(1).trim());
        String number = m.group(2).toUpperCase(Locale.ROOT);
        String rest = m.group(3) == null ? "" : m.group(3).replaceFirst("^[\\s,;/\\-–—:]+", "").trim();
        if (!rest.isEmpty() && (rest.matches(".*[0-9].*") || !rest.matches(".*\\p{L}.*"))) {
            return new AddrVerdict(AddrKind.STREET_SPLIT, "addr:street", original, null,
                    "texto com números depois do número da casa (\"" + rest + "\"): separe manualmente");
        }
        String hnNow = nz(tags.get("addr:housenumber"));
        if (hnNow != null && !hnNow.trim().equalsIgnoreCase(number)) {
            return new AddrVerdict(AddrKind.STREET_SPLIT, "addr:street", original, null,
                    "já existe addr:housenumber=" + hnNow + " diferente do número do nome da rua (" + number
                            + "): resolva manualmente");
        }
        Map<String, String> extra = new LinkedHashMap<>();
        if (hnNow == null) {
            extra.put("addr:housenumber", number);
        }
        StringBuilder note = new StringBuilder("depois da vírgula: número ").append(number);
        String subNow = nz(tags.get("addr:suburb"));
        if (!rest.isEmpty()) {
            if (subNow == null) {
                extra.put("addr:suburb", rest);
                note.append("; \"").append(rest).append("\" vai para addr:suburb (bairro) – confirme se é bairro ou cidade");
            } else if (!subNow.trim().equalsIgnoreCase(rest)) {
                note.append("; \"").append(rest).append("\" será descartado (addr:suburb já é \"").append(subNow).append("\")");
            }
        }
        return new AddrVerdict(AddrKind.STREET_SPLIT, "addr:street", original, streetPart, note.toString(), extra);
    }

    private static void street(List<AddrVerdict> out, String s, String original) {
        String clean = ABBREV.clean(s);
        boolean upper = NameRules.isAllUpper(s);
        if (!clean.equals(s)) {
            if (upper) {
                out.add(new AddrVerdict(AddrKind.STREET_UPPER, "addr:street", original, clean, null));
            }
            if (ABBREV.hasAbbreviation(upper ? ABBREV.toTitleCase(s) : s)) {
                out.add(new AddrVerdict(AddrKind.STREET_ABBREV, "addr:street", original, clean, null));
            }
        }
        String combined = clean;
        String typo = TypoRules.fix(clean);
        if (typo != null) {
            combined = typo;
        }
        String spelled = Numerals.spellStreetNumber(combined);
        if (spelled != null) {
            combined = spelled;
        }
        if (typo != null) {
            out.add(new AddrVerdict(AddrKind.STREET_TYPO, "addr:street", original, combined, "palavra com erro de digitação"));
        }
        if (Numerals.spellStreetNumber(clean) != null) {
            out.add(new AddrVerdict(AddrKind.STREET_NUMERAL, "addr:street", original, combined, "número por extenso"));
        }
    }

    // ------------------------------------------------------------------ addr:housenumber

    private static void housenumber(List<AddrVerdict> out, String raw) {
        String v = raw.trim();
        if (HN_OK.matcher(v).matches()) {
            return;
        }
        String f = fold(v);
        if (HN_SN.matcher(f).matches()) {
            out.add(new AddrVerdict(AddrKind.HN_SN, "addr:housenumber", raw, null,
                    "sem número: remove addr:housenumber e adiciona nohousenumber=yes", true, "nohousenumber", "yes"));
            return;
        }
        Matcher m = HN_PREFIX.matcher(f);
        if (m.matches()) {
            out.add(new AddrVerdict(AddrKind.HN_PREFIX, "addr:housenumber", raw, m.group(2).toUpperCase(Locale.ROOT), null));
            return;
        }
        String[] parts = v.split("[,;]");
        if (parts.length > 1) {
            List<String> ok = new ArrayList<>();
            boolean all = true;
            for (String p : parts) {
                String t = p.trim();
                if (HN_OK.matcher(t).matches()) {
                    ok.add(t);
                } else {
                    all = false;
                }
            }
            if (all) {
                String joined = String.join(";", ok);
                if (!joined.equals(v)) {
                    out.add(new AddrVerdict(AddrKind.HN_SEPARATOR, "addr:housenumber", raw, joined,
                            "vários números: separe com ponto e vírgula"));
                }
                return;
            }
        }
        out.add(new AddrVerdict(AddrKind.HN_TEXT, "addr:housenumber", raw, null,
                "texto no número (complemento, nome…): mantenha só o número"));
    }

    // ------------------------------------------------------------------ addr:state

    private static AddrVerdict state(String raw) {
        String v = raw.trim();
        if (UF_SET.contains(v)) {
            return null;
        }
        String up = v.toUpperCase(Locale.ROOT);
        if (UF_SET.contains(up)) {
            return new AddrVerdict(AddrKind.STATE_FORMAT, "addr:state", raw, up, "sigla da UF em maiúsculas");
        }
        String uf = STATE_NAMES.get(fold(v));
        if (uf != null) {
            return new AddrVerdict(AddrKind.STATE_FORMAT, "addr:state", raw, uf, "use a sigla da UF");
        }
        return new AddrVerdict(AddrKind.STATE_FORMAT, "addr:state", raw, null, "esperado: sigla de UF (ex.: PE)");
    }

    // ------------------------------------------------------------------ telefone

    /** Telefone no padrão +55 DD XXXXX-XXXX (celular) ou +55 DD XXXX-XXXX (fixo); vários separados por ";". */
    public static AddrVerdict phone(String key, String raw) {
        AddrKind kind = null;
        String note = null;
        boolean fixable = true;
        List<String> fixed = new ArrayList<>();
        for (String part : raw.split(";", -1)) {
            String p = part.trim();
            if (p.isEmpty() || PHONE_OK.matcher(p).matches()) {
                fixed.add(p);
                continue;
            }
            String d = p.replaceAll("[^0-9]", "");
            if (d.startsWith("0800") || d.startsWith("0300") || d.startsWith("0500") || d.startsWith("0900")
                    || (d.length() == 8 && (d.startsWith("4003") || d.startsWith("4004") || d.startsWith("3003")
                    || d.startsWith("4020") || d.startsWith("4009")))) {
                fixed.add(p); // 0800 e similares: ficam como estão
                continue;
            }
            if (d.startsWith("00") && d.length() > 4) {
                d = d.substring(2);
            }
            String national = d;
            if (d.startsWith("55") && (d.length() == 12 || d.length() == 13)) {
                national = d.substring(2);
            } else if (d.startsWith("0") && (d.length() == 11 || d.length() == 12)) {
                national = d.replaceFirst("^0+", "");
            }
            AddrKind k;
            String out = null;
            String n = null;
            if (national.length() == 11 && national.charAt(2) == '9' && national.charAt(0) != '0') {
                k = AddrKind.PHONE_FORMAT;
                out = "+55 " + national.substring(0, 2) + " " + national.substring(2, 7) + "-" + national.substring(7);
            } else if (national.length() == 10 && "2345".indexOf(national.charAt(2)) >= 0 && national.charAt(0) != '0') {
                k = AddrKind.PHONE_FORMAT;
                out = "+55 " + national.substring(0, 2) + " " + national.substring(2, 6) + "-" + national.substring(6);
            } else if (national.length() == 8 || national.length() == 9) {
                k = AddrKind.PHONE_NO_DDD;
                n = "falta o DDD";
            } else if (national.length() == 10 && "6789".indexOf(national.charAt(2)) >= 0) {
                k = AddrKind.PHONE_INVALID;
                n = "celular com 8 dígitos? (falta o 9 na frente)";
            } else {
                k = AddrKind.PHONE_INVALID;
                n = d.length() + " dígitos";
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
        return new AddrVerdict(kind, key, raw, fixable ? String.join(";", fixed) : null, note);
    }

    // ------------------------------------------------------------------ site

    /** Site sem esquema: sugere https:// (confira se o site responde em http). */
    public static AddrVerdict website(String key, String raw) {
        List<String> fixed = new ArrayList<>();
        boolean problem = false;
        boolean fixable = true;
        for (String part : raw.split(";", -1)) {
            String p = part.trim();
            if (p.isEmpty() || p.toLowerCase(Locale.ROOT).startsWith("http://")
                    || p.toLowerCase(Locale.ROOT).startsWith("https://")) {
                fixed.add(p);
                continue;
            }
            problem = true;
            if (DOMAIN.matcher(p).matches()) {
                fixed.add("https://" + p);
            } else {
                fixable = false;
                fixed.add(p);
            }
        }
        if (!problem) {
            return null;
        }
        return new AddrVerdict(AddrKind.WEBSITE, key, raw, fixable ? String.join(";", fixed) : null,
                fixable ? "assumido https:// (confira)" : "não parece um endereço de site");
    }
}
