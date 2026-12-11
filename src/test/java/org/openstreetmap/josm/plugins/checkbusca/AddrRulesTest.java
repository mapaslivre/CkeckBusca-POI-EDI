// SPDX-License-Identifier: GPL-2.0-or-later
// Copyright (C) 2026 Raphael de Assis <raphael@umbraosm.com.br>
// Plugin checkBusca-Poi-Edi para o JOSM. Veja o arquivo LICENSE.
package org.openstreetmap.josm.plugins.checkbusca;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Testes das regras de endereço, das consultas Overpass e do CSV, sem JOSM e sem rede. */
public final class AddrRulesTest {
    private static int failures;

    private static void check(boolean ok, String what) {
        if (!ok) {
            failures++;
            System.err.println("FALHA: " + what);
        }
    }

    private static Map<String, String> tags(String... kv) {
        Map<String, String> m = new HashMap<>();
        for (int i = 0; i < kv.length; i += 2) {
            m.put(kv[i], kv[i + 1]);
        }
        return m;
    }

    private static AddrVerdict find(Map<String, String> t, AddrKind k) {
        for (AddrVerdict v : AddrRules.classifyAll(t)) {
            if (v.kind == k) {
                return v;
            }
        }
        return null;
    }

    private static String sug(String key, String value, AddrKind k) {
        AddrVerdict v = find(tags(key, value), k);
        return v == null ? "(sem problema)" : String.valueOf(v.suggestion);
    }

    public static void main(String[] args) throws IOException {
        // CEP dentro do name
        AddrVerdict nc = NameCepRules.classify("47603156 - Padaria Central", null);
        check(nc != null && "Padaria Central".equals(nc.suggestion) && "addr:postcode".equals(nc.extraKey)
                && "47603-156".equals(nc.extraValue), "CEP no name 8 dígitos");
        check(NameCepRules.classify("Padaria Central", null) == null, "name sem CEP");
        check(NameCepRules.classify("Loja, 50030-220", "50030220").suggestion != null, "addr:postcode mesmos dígitos");
        check(NameCepRules.classify("Loja, 50030-220", "99999-999").suggestion == null, "addr:postcode diferente");
        check(OverpassSearch.buildQuery("BA", "", OverpassSearch.Query.NAME_CEP, 10).contains("^[0-9]{8}"), "query name CEP");
        // linha do Overpass: o veredito mantém remoção/extras
        {
            String[] tg = AddrRules.TAGS;
            StringBuilder sb = new StringBuilder("77\tnode");
            for (String k : tg) {
                sb.append('\t').append("addr:housenumber".equals(k) ? "s/n" : "addr:street".equals(k) ? "Av. João Antônio Pereira, 34 - Varginha" : "");
            }
            sb.append("\t-8.1\t-34.9\n");
            List<OverpassSearch.Row> rr = OverpassSearch.parseCsv(sb.toString(), "PE", OverpassSearch.Query.HOUSENUMBER);
            check(rr.size() == 1 && rr.get(0).verdict.removeSource && "yes".equals(rr.get(0).verdict.extras().get("nohousenumber"))
                    && rr.get(0).verdict.hasFix(), "linha s/n mantém remoção e nohousenumber");
            rr = OverpassSearch.parseCsv(sb.toString().replace("\ts/n", "\t"), "PE", OverpassSearch.Query.STREET_SPLIT);
            AddrVerdict sv0 = rr.isEmpty() ? null : rr.get(0).verdict;
            check(sv0 != null && "Avenida João Antônio Pereira".equals(sv0.suggestion)
                    && "Varginha".equals(sv0.extras().get("addr:suburb")), "linha split mantém extras: " + (sv0 == null ? "-" : sv0.display()));
        }
        // rua, número e bairro no addr:street
        String[][] splits = {
            {"Rua Joao Amaro Ferreira, 222 Cohab Massangano", "Rua Joao Amaro Ferreira", "222", "Cohab Massangano"},
            {"Avenida Tapuio, 01 Sao Goncalo", "Avenida Tapuio", "01", "Sao Goncalo"},
            {"Rua Terezinha Campos, 18 Joao De Deus", "Rua Terezinha Campos", "18", "Joao De Deus"},
            {"Rua A, 45", "Rua A", "45", null}};
        for (String[] sp : splits) {
            java.util.Map<String, String> t = new java.util.HashMap<>();
            t.put("addr:street", sp[0]);
            AddrVerdict sv = null;
            for (AddrVerdict v : AddrRules.classifyAll(t)) {
                if (v.kind == AddrKind.STREET_SPLIT) {
                    sv = v;
                }
            }
            check(sv != null && sp[1].equals(sv.suggestion) && sp[2].equals(sv.extras().get("addr:housenumber"))
                    && (sp[3] == null ? sv.extras().get("addr:suburb") == null : sp[3].equals(sv.extras().get("addr:suburb"))),
                    "split " + sp[0]);
        }
        java.util.Map<String, String> tc = new java.util.HashMap<>();
        tc.put("addr:street", "Rua A, 45 Centro");
        tc.put("addr:housenumber", "99");
        boolean noSug = false;
        for (AddrVerdict v : AddrRules.classifyAll(tc)) {
            noSug |= v.kind == AddrKind.STREET_SPLIT && v.suggestion == null;
        }
        check(noSug, "split com addr:housenumber diferente: sem sugestão");
        check(OverpassSearch.buildQuery("BA", "", OverpassSearch.Query.STREET_SPLIT, 10).contains("addr:street"), "query split");
        // addr:street
        check("Rua José de Almeida".equals(sug("addr:street", "R. José de Almeida", AddrKind.STREET_ABBREV)), "street abrev");
        check("Avenida Brasil".equals(sug("addr:street", "AV. BRASIL", AddrKind.STREET_UPPER)), "street upper");
        check("Rua São José".equals(sug("addr:street", "Rua Sao Jose", AddrKind.STREET_TYPO)), "street typo");
        check("Rua Dez".equals(sug("addr:street", "Rua 10", AddrKind.STREET_NUMERAL)), "street numeral");
        check("Rua São José".equals(sug("addr:street", "R. Sao Jose", AddrKind.STREET_TYPO)), "typo combinado com abreviação");
        check(AddrRules.classifyAll(tags("addr:street", "Rua das Flores", "addr:housenumber", "12")).isEmpty(), "endereço ok");

        // número
        for (String sn : new String[] {"S/N", "sn", "Sem número", "s.n.", "s/n", "S/Nº", " s/n "}) {
            AddrVerdict v = find(tags("addr:housenumber", sn), AddrKind.HN_SN);
            check(v != null && v.removeSource && v.hasFix() && "nohousenumber".equals(v.extraKey) && "yes".equals(v.extraValue)
                    && v.suggestion == null && "nohousenumber=yes".equals(v.copyText()), "s/n -> nohousenumber: " + sn);
            check(find(tags("addr:housenumber", sn), AddrKind.WHITESPACE) == null, "s/n sem ruído de espaços: " + sn);
        }
        check(find(tags("addr:housenumber", "12"), AddrKind.HN_SN) == null, "12 não é s/n");
        check("123".equals(sug("addr:housenumber", "nº 123", AddrKind.HN_PREFIX)), "nº 123");
        check("45A".equals(sug("addr:housenumber", "N° 45a", AddrKind.HN_PREFIX)), "N° 45a");
        check("12;14".equals(sug("addr:housenumber", "12, 14", AddrKind.HN_SEPARATOR)), "12, 14");
        check("null".equals(sug("addr:housenumber", "Casa 2 fundos", AddrKind.HN_TEXT)), "texto");
        for (String ok : new String[] {"123", "12A", "12-B", "12/14"}) {
            check(AddrRules.classifyAll(tags("addr:housenumber", ok)).isEmpty(), "número ok: " + ok);
        }

        // cidade e estado
        check("Recife".equals(sug("addr:city", "RECIFE", AddrKind.CITY_UPPER)), "cidade");
        check("São José dos Campos".equals(sug("addr:city", "SÃO JOSÉ DOS CAMPOS", AddrKind.CITY_UPPER)), "cidade composta");
        check("PE".equals(sug("addr:state", "Pernambuco", AddrKind.STATE_FORMAT)), "estado por extenso");
        check("PE".equals(sug("addr:state", "pe", AddrKind.STATE_FORMAT)), "estado minúsculo");
        check("SP".equals(sug("addr:state", "São Paulo", AddrKind.STATE_FORMAT)), "São Paulo");
        check("null".equals(sug("addr:state", "Xyz", AddrKind.STATE_FORMAT)), "estado inválido");
        check(find(tags("addr:state", "PE"), AddrKind.STATE_FORMAT) == null, "estado ok");

        // nome de POI e espaços
        check("Banco do Brasil".equals(sug("name", "BANCO DO BRASIL", AddrKind.NAME_UPPER)), "POI maiúsculo");
        check(find(tags("name", "KFC"), AddrKind.NAME_UPPER) == null, "sigla de uma palavra não é flagrada");
        check("Padaria Pão".equals(sug("name", " Padaria  Pão ", AddrKind.WHITESPACE)), "espaços");

        // telefone
        String[][] ph = {
            {"(81) 99999-1234", "+55 81 99999-1234"}, {"81 3333-4444", "+55 81 3333-4444"},
            {"+5581999991234", "+55 81 99999-1234"}, {"081 3333 4444", "+55 81 3333-4444"},
            {"55 81 3333 4444", "+55 81 3333-4444"}, {"(81)33334444;81999991234", "+55 81 3333-4444;+55 81 99999-1234"},
            {"+55 55 3222-1234", "(sem problema)"}, {"+55 81 3333-4444", "(sem problema)"},
            {"0800 123 4567", "(sem problema)"}, {"3333-4444", "null"}, {"99999-1234", "null"}, {"123", "null"},
            {"81 8888-7777", "null"}};
        for (String[] p : ph) {
            AddrVerdict v = AddrRules.phone("phone", p[0]);
            String got = v == null ? "(sem problema)" : String.valueOf(v.suggestion);
            check(p[1].equals(got), "telefone " + p[0] + " -> " + got);
        }
        check(AddrRules.phone("phone", "3333-4444").kind == AddrKind.PHONE_NO_DDD, "sem DDD");
        check(AddrRules.phone("phone", "81 8888-7777").kind == AddrKind.PHONE_INVALID, "celular de 8 dígitos");
        check(AddrRules.phone("phone", "81 3333-4444").kind == AddrKind.PHONE_FORMAT, "formato");

        // site
        check("https://www.loja.com.br".equals(AddrRules.website("website", "www.loja.com.br").suggestion), "site www");
        check("https://loja.com.br/contato".equals(AddrRules.website("website", "loja.com.br/contato").suggestion), "site domínio");
        check(AddrRules.website("website", "http://loja.com.br") == null && AddrRules.website("website", "https://x.com") == null,
                "site ok");
        check(AddrRules.website("website", "@loja").suggestion == null, "site inválido");

        // CEP dentro do classificador geral
        check("50030-220".equals(sug("addr:postcode", "50030220", AddrKind.CEP_NO_HYPHEN)), "CEP");

        // sem rua
        check(AddrRules.noStreet(tags("addr:housenumber", "12")) != null
                && AddrRules.noStreet(tags("addr:housenumber", "12", "addr:street", "Rua A")) == null, "sem rua");

        // consultas
        for (OverpassSearch.Query q : OverpassSearch.Query.values()) {
            String qs = OverpassSearch.buildQuery("PE", "Recife", q, 100);
            check(qs.contains("nwr(area.a)") && qs.contains("out center 100;") && qs.contains("BR-PE")
                    && qs.contains("\"addr:street\",\"addr:housenumber\""), "query " + q);
        }
        String pq = OverpassSearch.buildQuery("PE", "", OverpassSearch.Query.PHONE, 10);
        check(pq.contains("[\"phone\"!~\"^[+]55 ") && pq.contains("[\"contact:mobile\"]"), "query telefone");
        String sl = OverpassSearch.buildQuery("PE", "Recife", OverpassSearch.Query.CEP, 10,
                OverpassSearch.Slice.neighbourhood("Boa Viagem"));
        check(sl.contains("map_to_area->.n;") && sl.contains("nwr(area.a)(area.n)"), "fatia bairro");

        // CSV: id, tipo, 12 tags, lat, lon
        String csv = "1\tnode\tR. A\t12\t\t\t50030220\tBANCO DO BRASIL\t\t\t\t\t\t\t-8.1\t-34.9\n"
                + "2\tway\tRua B\t\t\t\t\t\t\t\t\t\twww.x.com\t\t-8.2\t-34.8\n"
                + "3\tnode\tRua C\t5\t\t\t50030-220\tLoja\t\t\t\t\t\t\t-8.3\t-34.7\n"
                + "lixo\n";
        List<OverpassSearch.Row> rows = OverpassSearch.parseCsv(csv, "PE", OverpassSearch.Query.CEP);
        check(rows.size() == 1 && rows.get(0).id == 1 && "node".equals(rows.get(0).type)
                && rows.get(0).verdict.suggestion.equals("50030-220") && Math.abs(rows.get(0).lat + 8.1) < 1e-9, "parse CEP");
        rows = OverpassSearch.parseCsv(csv, "PE", OverpassSearch.Query.STREET_ABBREV);
        check(rows.size() == 1 && "Rua A".equals(rows.get(0).verdict.suggestion), "parse street");
        rows = OverpassSearch.parseCsv(csv, "PE", OverpassSearch.Query.WEBSITE);
        check(rows.size() == 1 && rows.get(0).id == 2 && "w2".equals(rows.get(0).shortId()), "parse site");
        rows = OverpassSearch.parseCsv(csv, "PE", OverpassSearch.Query.NAME_UPPER);
        check(rows.size() == 1 && rows.get(0).id == 1, "parse nome");
        rows = OverpassSearch.parseCsv("9\tnode\t\t77\t\t\t\t\t\t\t\t\t\t\t-8\t-34\n", "PE", OverpassSearch.Query.NO_STREET);
        check(rows.size() == 1 && rows.get(0).verdict.kind == AddrKind.NO_STREET, "parse sem rua");

        // status por tipo+id
        Path dir = Files.createTempDirectory("checkbusca-test");
        StatusStore st = StatusStore.load(dir.resolve("status.properties"));
        st.set(1, AddrKind.WEBSITE, StatusStore.Status.FIXED);
        st.save();
        check(StatusStore.load(dir.resolve("status.properties")).get(1, AddrKind.WEBSITE) == StatusStore.Status.FIXED, "status");

        if (failures > 0) {
            System.err.println(failures + " falha(s)");
            System.exit(1);
        }
        System.out.println("AddrRulesTest: todos os testes passaram");
    }
}
