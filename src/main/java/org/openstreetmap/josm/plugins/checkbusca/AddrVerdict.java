// SPDX-License-Identifier: GPL-2.0-or-later
// Copyright (C) 2026 Raphael de Assis <raphael@umbraosm.com.br>
// Plugin checkBusca-Poi-Edi para o JOSM. Veja o arquivo LICENSE.
package org.openstreetmap.josm.plugins.checkbusca;

/** Resultado da classificação de um objeto (nó, via ou relação) a partir de suas tags de endereço/POI. */
public final class AddrVerdict {
    public final AddrKind kind;
    /** Tag de onde veio o valor atual (name, alt_name, official_name, loc_name ou vazio). */
    public final String sourceKey;
    public final String current;
    /** Sugestão para a tag name; pode ser nula se não houver sugestão automática. */
    public final String suggestion;
    /** Explicação curta do problema (pode ser nula). */
    public final String note;

    public AddrVerdict(AddrKind kind, String sourceKey, String current, String suggestion) {
        this(kind, sourceKey, current, suggestion, null);
    }

    /** Se verdadeiro, a correção apaga a tag de origem (sourceKey) em vez de trocar o valor. */
    public final boolean removeSource;
    /** Segunda tag a definir junto com a correção (ex.: nohousenumber=yes); nula se não houver. */
    public final String extraKey;
    public final String extraValue;
    /** Todas as tags extras (a primeira é extraKey/extraValue); vazio se não houver. */
    private final java.util.Map<String, String> extras = new java.util.LinkedHashMap<>();

    public AddrVerdict(AddrKind kind, String sourceKey, String current, String suggestion, String note) {
        this(kind, sourceKey, current, suggestion, note, false, null, null);
    }

    public AddrVerdict(AddrKind kind, String sourceKey, String current, String suggestion, String note,
                       boolean removeSource, String extraKey, String extraValue) {
        this.kind = kind;
        this.sourceKey = sourceKey;
        this.current = current;
        this.suggestion = suggestion;
        this.note = note;
        this.removeSource = removeSource;
        this.extraKey = extraKey;
        this.extraValue = extraValue;
        if (extraKey != null) {
            extras.put(extraKey, extraValue);
        }
    }

    /** Veredito que define várias tags extras de uma vez (ex.: addr:housenumber e addr:suburb). */
    public AddrVerdict(AddrKind kind, String sourceKey, String current, String suggestion, String note,
                       java.util.Map<String, String> extraTags) {
        this(kind, sourceKey, current, suggestion, note, false,
                extraTags.isEmpty() ? null : extraTags.keySet().iterator().next(),
                extraTags.isEmpty() ? null : extraTags.values().iterator().next());
        extras.putAll(extraTags);
    }

    /** Cópia do veredito com outra observação, mantendo remoção da tag e todas as tags extras. */
    public AddrVerdict withNote(String newNote) {
        AddrVerdict v = new AddrVerdict(kind, sourceKey, current, suggestion, newNote, removeSource, extraKey, extraValue);
        v.extras.clear();
        v.extras.putAll(extras);
        return v;
    }

    /** Tags extras a gravar junto com a correção (cópia). */
    public java.util.Map<String, String> extras() {
        return new java.util.LinkedHashMap<>(extras);
    }

    private String extrasText() {
        StringBuilder sb = new StringBuilder();
        for (java.util.Map.Entry<String, String> e : extras.entrySet()) {
            sb.append(sb.length() == 0 ? "" : ", ").append(e.getKey()).append('=').append(e.getValue());
        }
        return sb.toString();
    }

    /** Há correção automática (novo valor, ou remoção da tag com outra tag no lugar). */
    public boolean hasFix() {
        return suggestion != null || removeSource;
    }

    /** Texto da coluna de sugestão. */
    public String display() {
        if (removeSource) {
            return "remover " + sourceKey + (extras.isEmpty() ? "" : " e adicionar " + extrasText());
        }
        if (suggestion == null) {
            return "";
        }
        return extras.isEmpty() ? suggestion : suggestion + "   (+ " + extrasText() + ")";
    }

    /** Texto para "Copiar sugestão". */
    public String copyText() {
        if (removeSource) {
            return extrasText();
        }
        return suggestion == null ? "" : suggestion;
    }
}
