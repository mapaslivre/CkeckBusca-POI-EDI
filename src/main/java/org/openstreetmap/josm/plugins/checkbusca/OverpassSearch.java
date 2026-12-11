// SPDX-License-Identifier: GPL-2.0-or-later
// Copyright (C) 2026 Raphael de Assis <raphael@umbraosm.com.br>
// Plugin checkBusca-Poi-Edi para o JOSM. Veja o arquivo LICENSE.
package org.openstreetmap.josm.plugins.checkbusca;

import java.io.IOException;
import java.net.ProxySelector;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Busca no Brasil por problemas em endereços (addr:*), telefones, sites e nomes de POIs/edificações, por estado,
 * município e bairro. Monta consultas Overpass, lê o CSV e classifica com {@link AddrRules}. Sem dependência do JOSM.
 */
public final class OverpassSearch {

    public static final String DEFAULT_ENDPOINT = "https://overpass-api.de/api/interpreter";

    public static final String[] UFS = AddrRules.UFS;

    private static final String LOWER = "a-záàâãäéèêíìîóòôõöúùûüç";
    private static final String NUMERAL_RE = "^(Rua|Avenida|Travessa|Alameda|Beco|Viela|Pra[cç]a|Largo|Estrada|Via|Caminho"
            + "|Passagem|Servid[aã]o|Ladeira) ([1-9][0-9]{0,2}|1[º°]) ?($| )";
    private static final String PHONE_OK = "^[+]55 [1-9][0-9] (9[0-9]{4}|[2-5][0-9]{3})-[0-9]{4}$";
    private static final String POI_KEYS = "^(amenity|shop|office|tourism|leisure|craft|healthcare|building)$";

    /** Consultas de QA de endereço. */
    public enum Query {
        CEP("CEP fora do padrão XXXXX-XXX", AddrKind.CEP_NO_HYPHEN, AddrKind.CEP_SEPARATOR, AddrKind.CEP_SEVEN,
                AddrKind.CEP_INVALID),
        NAME_CEP("CEP dentro do name (→ addr:postcode)", AddrKind.NAME_CEP),
        STREET_ABBREV("addr:street abreviado (R., Av.)", AddrKind.STREET_ABBREV),
        STREET_UPPER("addr:street em maiúsculas", AddrKind.STREET_UPPER),
        STREET_TYPO("addr:street com erro de digitação", AddrKind.STREET_TYPO),
        STREET_NUMERAL("addr:street com número (Rua 10)", AddrKind.STREET_NUMERAL),
        STREET_SPLIT("addr:street com número/bairro (Rua X, 222 Bairro)", AddrKind.STREET_SPLIT),
        HOUSENUMBER("Número fora do padrão (s/n, nº, vírgula)", AddrKind.HN_SN, AddrKind.HN_PREFIX,
                AddrKind.HN_SEPARATOR, AddrKind.HN_TEXT),
        PHONE("Telefone fora do padrão +55 DD …", AddrKind.PHONE_FORMAT, AddrKind.PHONE_NO_DDD, AddrKind.PHONE_INVALID),
        WEBSITE("Site sem http(s)://", AddrKind.WEBSITE),
        CITY_STATE("addr:city maiúsculo / addr:state ≠ UF", AddrKind.CITY_UPPER, AddrKind.STATE_FORMAT),
        NAME_UPPER("Nome de POI em maiúsculas", AddrKind.NAME_UPPER),
        WHITESPACE("Espaços sobrando (name, addr:*)", AddrKind.WHITESPACE),
        NO_STREET("Número sem rua (addr:street)", AddrKind.NO_STREET);

        private final String label;
        private final Set<AddrKind> kinds;

        Query(String label, AddrKind first, AddrKind... more) {
            this.label = label;
            this.kinds = EnumSet.of(first, more);
        }

        public String getLabel() {
            return label;
        }

        public Set<AddrKind> getKinds() {
            return kinds;
        }
    }

    /** Uma fatia do município: um bairro (limite administrativo) ou uma parte retangular. */
    public static final class Slice {
        public final String label;
        public final String bairro;
        public final double[] bbox; // sul, oeste, norte, leste

        private Slice(String label, String bairro, double[] bbox) {
            this.label = label;
            this.bairro = bairro;
            this.bbox = bbox;
        }

        public static Slice neighbourhood(String name) {
            return new Slice("bairro " + name, name, null);
        }

        public static Slice tile(String label, double s, double w, double n, double e) {
            return new Slice(label, null, new double[] {s, w, n, e});
        }
    }

    /** Um objeto (nó, via ou relação) encontrado na busca. */
    public static final class Row {
        public final long id;
        /** "way", "node" ou "relation". */
        public final String type;
        public final String uf;
        public final double lat;
        public final double lon;
        public final AddrVerdict verdict;

        public Row(long id, String type, String uf, double lat, double lon, AddrVerdict verdict) {
            this.id = id;
            this.type = type;
            this.uf = uf;
            this.lat = lat;
            this.lon = lon;
            this.verdict = verdict;
        }

        /** Identificador único para o arquivo de status (nós e relações ganham um deslocamento). */
        public long statusId() {
            return "node".equals(type) ? id + 2_000_000_000_000_000L
                    : "relation".equals(type) ? id + 4_000_000_000_000_000L : id;
        }

        /** Ex.: w123, n45, r6. */
        public String shortId() {
            return type.charAt(0) + Long.toString(id);
        }
    }

    private OverpassSearch() {
    }

    private static String esc(String v) {
        return v.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private static String union(String key, String valueRegex) {
        return "[\"" + key + "\"][\"" + key + "\"!~\"" + valueRegex + "\"]";
    }

    /** Monta a consulta Overpass QL para uma consulta de QA num estado (UF) e, opcionalmente, num município. */
    public static String buildQuery(String uf, String municipio, Query query, int cap) {
        return buildQuery(uf, municipio, query, cap, null);
    }

    private static String area(String uf, String municipio) {
        StringBuilder q = new StringBuilder();
        q.append("area[\"ISO3166-2\"=\"BR-").append(uf.trim().toUpperCase(java.util.Locale.ROOT)).append("\"]->.s;\n");
        if (municipio != null && !municipio.trim().isEmpty()) {
            q.append("rel[\"boundary\"=\"administrative\"][\"admin_level\"=\"8\"][\"name\"=\"")
                    .append(esc(municipio.trim())).append("\"](area.s);map_to_area->.a;\n");
        } else {
            q.append(".s->.a;\n");
        }
        return q.toString();
    }

    /** Como {@link #buildQuery(String, String, Query, int)}, restrita a um bairro ou parte do município. */
    public static String buildQuery(String uf, String municipio, Query query, int cap, Slice slice) {
        StringBuilder q = new StringBuilder("[out:csv(::id,::type");
        for (String t : AddrRules.TAGS) {
            q.append(",\"").append(t).append('"');
        }
        q.append(",::lat,::lon;false;\"\\t\")][timeout:240];\n");
        q.append(area(uf, municipio));
        String sliceFilter = "";
        if (slice != null && slice.bairro != null) {
            q.append("rel[\"boundary\"=\"administrative\"][\"admin_level\"~\"^(9|10)$\"][\"name\"=\"")
                    .append(esc(slice.bairro)).append("\"](area.a);map_to_area->.n;\n");
            sliceFilter = "(area.n)";
        } else if (slice != null && slice.bbox != null) {
            sliceFilter = String.format(java.util.Locale.ROOT, "(%.5f,%.5f,%.5f,%.5f)",
                    slice.bbox[0], slice.bbox[1], slice.bbox[2], slice.bbox[3]);
        }
        List<String> filters = new ArrayList<>();
        switch (query) {
            case CEP:
                filters.add(union("addr:postcode", "^[0-9]{5}-[0-9]{3}$"));
                break;
            case NAME_CEP:
                filters.add("[\"name\"~\"[0-9]{5}-[0-9]{3}|[0-9]{2}[.][0-9]{3}-[0-9]{3}|[Cc][Ee][Pp][ :.-]*[0-9]{2}|^[0-9]{8}([^0-9]|$)|[,;:–-] ?[0-9]{8}$\"][!\"highway\"]");
                break;
            case STREET_ABBREV:
                filters.add("[\"addr:street\"~\"" + AbbrevSet.brazil().overpassRegex() + "\",i]");
                break;
            case STREET_UPPER:
                filters.add("[\"addr:street\"!~\"[" + LOWER + "]\"][\"addr:street\"~\"[A-Z].*[A-Z].*[A-Z]\"]");
                break;
            case STREET_TYPO:
                filters.add("[\"addr:street\"~\"" + TypoRules.overpassRegex() + "\",i]");
                break;
            case STREET_NUMERAL:
                filters.add("[\"addr:street\"~\"" + NUMERAL_RE + "\",i]");
                break;
            case STREET_SPLIT:
                filters.add("[\"addr:street\"~\",[ ]*[0-9]\"]");
                break;
            case HOUSENUMBER:
                filters.add("[\"addr:housenumber\"~\"[A-Za-z]{2}|[,º°]|^ | $|[Ss]/[Nn]|[Ss][.][Nn]\"]");
                break;
            case PHONE:
                for (String k : new String[] {"phone", "contact:phone", "mobile", "contact:mobile"}) {
                    filters.add(union(k, PHONE_OK));
                }
                break;
            case WEBSITE:
                filters.add(union("website", "^[Hh][Tt][Tt][Pp][Ss]?://"));
                filters.add(union("contact:website", "^[Hh][Tt][Tt][Pp][Ss]?://"));
                break;
            case CITY_STATE:
                filters.add("[\"addr:city\"!~\"[" + LOWER + "]\"][\"addr:city\"~\"[A-Z].*[A-Z].*[A-Z]\"]");
                filters.add(union("addr:state", "^(" + String.join("|", AddrRules.UFS) + ")$"));
                break;
            case NAME_UPPER:
                filters.add("[\"name\"!~\"[" + LOWER + "]\"][\"name\"~\"[A-Z]{2,} [A-Z]{2,}\"][~\"" + POI_KEYS + "\"~\".\"]");
                break;
            case WHITESPACE:
                for (String k : new String[] {"name", "addr:street", "addr:housenumber", "addr:city"}) {
                    filters.add("[\"" + k + "\"~\"^ | $|  \"][!\"highway\"]");
                }
                break;
            case NO_STREET:
            default:
                filters.add("[\"addr:housenumber\"][!\"addr:street\"][!\"addr:place\"]");
                break;
        }
        q.append("(\n");
        for (String f : filters) {
            q.append("nwr(area.a)").append(sliceFilter).append(f).append(";\n");
        }
        q.append(");\nout center ").append(cap).append(";");
        return q.toString();
    }

    /** Nomes dos bairros (limites administrativos nível 9/10) dentro do município. */
    public static List<String> listNeighbourhoods(String endpoint, String uf, String municipio)
            throws IOException, InterruptedException {
        String q = "[out:csv(name;false;\"\\t\")][timeout:120];\n" + area(uf, municipio)
                + "rel(area.a)[\"boundary\"=\"administrative\"][\"admin_level\"~\"^(9|10)$\"][\"name\"];\nout tags;";
        java.util.TreeSet<String> names = new java.util.TreeSet<>();
        for (String line : fetch(endpoint, q).split("\n")) {
            if (!line.trim().isEmpty()) {
                names.add(line.trim());
            }
        }
        return new ArrayList<>(names);
    }

    /** Retângulo (sul, oeste, norte, leste) do município, ou null se não encontrado. */
    public static double[] municipalityBounds(String endpoint, String uf, String municipio)
            throws IOException, InterruptedException {
        String q = "[out:json][timeout:60];\n"
                + "area[\"ISO3166-2\"=\"BR-" + uf.trim().toUpperCase(java.util.Locale.ROOT) + "\"]->.s;\n"
                + "rel[\"boundary\"=\"administrative\"][\"admin_level\"=\"8\"][\"name\"=\"" + esc(municipio.trim())
                + "\"](area.s);\nout bb;";
        return parseBounds(fetch(endpoint, q));
    }

    /** Lê minlat/minlon/maxlat/maxlon do JSON de "out bb" (união de todos os elementos). */
    public static double[] parseBounds(String json) {
        double s = Double.POSITIVE_INFINITY;
        double w = Double.POSITIVE_INFINITY;
        double n = Double.NEGATIVE_INFINITY;
        double e = Double.NEGATIVE_INFINITY;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile(
                "\"minlat\":\\s*(-?[0-9.]+)\\s*,\\s*\"minlon\":\\s*(-?[0-9.]+)\\s*,\\s*\"maxlat\":\\s*(-?[0-9.]+)\\s*,\\s*\"maxlon\":\\s*(-?[0-9.]+)")
                .matcher(json);
        boolean any = false;
        while (m.find()) {
            any = true;
            s = Math.min(s, Double.parseDouble(m.group(1)));
            w = Math.min(w, Double.parseDouble(m.group(2)));
            n = Math.max(n, Double.parseDouble(m.group(3)));
            e = Math.max(e, Double.parseDouble(m.group(4)));
        }
        return any ? new double[] {s, w, n, e} : null;
    }

    /** Divide o retângulo em partes (cerca de 5 km de lado, entre 2x2 e 8x8). */
    public static List<Slice> tiles(double[] b) {
        double span = Math.max(b[2] - b[0], b[3] - b[1]);
        int n = (int) Math.max(2, Math.min(8, Math.ceil(span / 0.05 - 1e-9)));
        List<Slice> out = new ArrayList<>();
        double dLat = (b[2] - b[0]) / n;
        double dLon = (b[3] - b[1]) / n;
        int k = 0;
        for (int i = 0; i < n; i++) {
            for (int j = 0; j < n; j++) {
                k++;
                out.add(Slice.tile("parte " + k + "/" + (n * n), b[0] + i * dLat, b[1] + j * dLon,
                        b[0] + (i + 1) * dLat, b[1] + (j + 1) * dLon));
            }
        }
        return out;
    }

    /**
     * Converte o CSV (separado por tabulação, sem cabeçalho: id, tipo, 12 tags de {@link AddrRules#TAGS}, lat, lon)
     * em linhas classificadas, mantendo só os problemas que a consulta procura.
     */
    public static List<Row> parseCsv(String csv, String uf, Query query) {
        List<Row> rows = new ArrayList<>();
        int n = AddrRules.TAGS.length;
        for (String line : csv.split("\n")) {
            String[] c = line.split("\t", -1);
            if (c.length < n + 4) {
                continue;
            }
            try {
                long id = Long.parseLong(c[0].trim());
                String type = c[1].trim();
                if (!"node".equals(type) && !"way".equals(type) && !"relation".equals(type)) {
                    continue;
                }
                Map<String, String> tags = new HashMap<>();
                for (int i = 0; i < n; i++) {
                    if (!c[2 + i].isEmpty()) {
                        tags.put(AddrRules.TAGS[i], c[2 + i]);
                    }
                }
                double lat = c[n + 2].trim().isEmpty() ? Double.NaN : Double.parseDouble(c[n + 2].trim());
                double lon = c[n + 3].trim().isEmpty() ? Double.NaN : Double.parseDouble(c[n + 3].trim());
                List<AddrVerdict> verdicts = query == Query.NO_STREET
                        ? Collections.singletonList(AddrRules.noStreet(tags)) : AddrRules.classifyAll(tags);
                for (AddrVerdict v : verdicts) {
                    if (v != null && query.getKinds().contains(v.kind)) {
                        String where = tags.getOrDefault("addr:street", "") + " " + tags.getOrDefault("addr:housenumber", "");
                        String label = tags.getOrDefault("name", "");
                        String extra = (label + " " + where).trim();
                        rows.add(new Row(id, type, uf, lat, lon, extra.isEmpty() ? v
                                : v.withNote((v.note == null ? "" : v.note + " – ") + extra)));
                    }
                }
            } catch (NumberFormatException ex) {
                // linha inesperada: ignora
            }
        }
        return rows;
    }

    /** Executa a consulta (com uma nova tentativa em caso de 429/504) e devolve o CSV. */
    public static String fetch(String endpoint, String query) throws IOException, InterruptedException {
        IOException last = null;
        for (int attempt = 0; attempt < 2; attempt++) {
            try {
                return post(endpoint, query);
            } catch (RetryableException ex) {
                last = ex;
                Thread.sleep(20_000L);
            }
        }
        throw last != null ? last : new IOException("Falha desconhecida no Overpass");
    }

    private static final class RetryableException extends IOException {
        private static final long serialVersionUID = 1L;

        RetryableException(String msg) {
            super(msg);
        }
    }

    private static String post(String endpoint, String query) throws IOException, InterruptedException {
        HttpClient client = HttpClient.newBuilder()
                .proxy(ProxySelector.getDefault())
                .connectTimeout(Duration.ofSeconds(20))
                .build();
        HttpRequest req = HttpRequest.newBuilder(URI.create(endpoint))
                .timeout(Duration.ofSeconds(300))
                .header("User-Agent", "CheckBusca-JOSM/1.0.0")
                .header("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
                .POST(HttpRequest.BodyPublishers.ofString(
                        "data=" + URLEncoder.encode(query, StandardCharsets.UTF_8)))
                .build();
        HttpResponse<String> resp = client.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        int status = resp.statusCode();
        if (status == 429 || status == 504) {
            throw new RetryableException("Overpass ocupado (HTTP " + status + ")");
        }
        if (status != 200) {
            throw new IOException("Overpass respondeu HTTP " + status);
        }
        String body = resp.body();
        String head = body.length() > 200 ? body.substring(0, 200) : body;
        if (head.contains("<?xml") || head.contains("<html") || head.contains("<remark")) {
            throw new IOException("Overpass retornou erro (consulta grande demais ou tempo esgotado). "
                    + "Reduza o limite, escolha um município ou tente de novo mais tarde.");
        }
        return body;
    }
}
