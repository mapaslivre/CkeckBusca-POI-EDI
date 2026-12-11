// SPDX-License-Identifier: GPL-2.0-or-later
// Copyright (C) 2026 Raphael de Assis <raphael@umbraosm.com.br>
// Plugin checkBusca-Poi-Edi para o JOSM. Veja o arquivo LICENSE.
package org.openstreetmap.josm.plugins.checkbusca;

/** Tipos de problema detectados em tags addr:* e em dados de POIs/edificações (sem dependência do JOSM). */
public enum AddrKind {
    CEP_NO_HYPHEN("CEP sem hífen"),
    CEP_SEPARATOR("CEP com separador errado"),
    CEP_SEVEN("CEP com 7 dígitos"),
    CEP_INVALID("CEP inválido"),
    NAME_CEP("CEP dentro do name → addr:postcode"),
    STREET_ABBREV("addr:street abreviado"),
    STREET_UPPER("addr:street em maiúsculas"),
    STREET_TYPO("addr:street com erro de digitação"),
    STREET_NUMERAL("addr:street com número em algarismos"),
    STREET_SPLIT("addr:street com número e bairro (Rua X, 222 Bairro)"),
    HN_SN("Número s/n → nohousenumber=yes"),
    HN_PREFIX("Número com prefixo (nº, n°)"),
    HN_SEPARATOR("Números separados por vírgula"),
    HN_TEXT("Número com texto"),
    PHONE_FORMAT("Telefone fora do padrão"),
    PHONE_NO_DDD("Telefone sem DDD"),
    PHONE_INVALID("Telefone inválido"),
    WEBSITE("Site sem http(s)://"),
    CITY_UPPER("addr:city em maiúsculas"),
    STATE_FORMAT("addr:state fora do padrão (UF)"),
    NAME_UPPER("Nome do POI em maiúsculas"),
    WHITESPACE("Espaços sobrando"),
    NO_STREET("Número sem rua (addr:street)");

    private final String label;

    AddrKind(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
