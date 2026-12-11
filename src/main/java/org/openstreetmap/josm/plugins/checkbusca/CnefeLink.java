// SPDX-License-Identifier: GPL-2.0-or-later
// Copyright (C) 2026 Raphael de Assis <raphael@umbraosm.com.br>
// Plugin checkBusca-Poi-Edi para o JOSM. Veja o arquivo LICENSE.
package org.openstreetmap.josm.plugins.checkbusca;

import java.util.Locale;

/** Link para a camada de faces do CNEFE (cnefe.mapaslivre.com.br) centrada num ponto. */
public final class CnefeLink {

    public static final String BASE = "https://cnefe.mapaslivre.com.br/faces.php";
    public static final int ZOOM = 19;

    private CnefeLink() {
    }

    /** Ex.: https://cnefe.mapaslivre.com.br/faces.php#map=19/-8.12345/-34.90123 */
    public static String url(double lat, double lon) {
        return url(lat, lon, ZOOM);
    }

    public static String url(double lat, double lon, int zoom) {
        return String.format(Locale.ROOT, "%s#map=%d/%.5f/%.5f", BASE, zoom, lat, lon);
    }
}
