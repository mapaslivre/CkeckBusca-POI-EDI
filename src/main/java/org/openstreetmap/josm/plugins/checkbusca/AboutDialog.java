// SPDX-License-Identifier: GPL-2.0-or-later
// Copyright (C) 2026 Raphael de Assis <raphael@umbraosm.com.br>
// Plugin checkBusca-Poi-Edi para o JOSM. Veja o arquivo LICENSE.
package org.openstreetmap.josm.plugins.checkbusca;

import static org.openstreetmap.josm.tools.I18n.tr;

import java.awt.Component;
import java.io.File;
import java.net.URL;
import java.util.jar.JarFile;

import javax.swing.JLabel;
import javax.swing.JOptionPane;

/**
 * Janela "Sobre" do plugin: desenvolvedor, contato, data de criação e licença.
 */
final class AboutDialog {

    static final String PLUGIN_NAME = "checkBusca-Poi-Edi";
    static final String DEVELOPER = "Raphael de Assis";
    static final String EMAIL = "raphael@umbraosm.com.br";
    static final String OSM_USER = "raphaelmirc";
    static final String CREATED = "11/12/2026";
    static final String LICENSE = "GNU GPL v2 ou posterior (GPL-2.0-or-later)";
    static final String REPO = "https://github.com/mapaslivre/CkeckBusca-POI-EDI";

    private static String version;

    private AboutDialog() {
        // classe utilitária
    }

    static void show(Component parent) {
        String html = "<html><body style='width:360px'>"
                + "<h2 style='margin:0'>" + PLUGIN_NAME + "</h2>"
                + "<p>" + tr("Plugin para o JOSM que faz o QA de endereços (addr:*), telefones, sites e nomes "
                        + "de POIs e edificações do Brasil, com busca por estado, município e bairro via "
                        + "Overpass e correção revisada pelo mapeador.") + "</p>"
                + "<br><table cellpadding='2'>"
                + row(tr("Versão:"), getVersion())
                + row(tr("Desenvolvedor:"), DEVELOPER)
                + row(tr("Contato:"), EMAIL)
                + row(tr("ID OSM:"), OSM_USER)
                + row(tr("Criado em:"), CREATED)
                + row(tr("Licença:"), LICENSE)
                + row(tr("Código-fonte:"), REPO)
                + "</table>"
                + "<br><p><i>" + tr("Este plugin é software livre: você pode redistribuí-lo e/ou modificá-lo "
                        + "nos termos da GNU GPL v2 ou posterior. Ele é distribuído sem nenhuma garantia.")
                + "</i></p>"
                + "<p><i>" + tr("Os dados consultados são do OpenStreetMap, licenciados sob a ODbL, "
                        + "© colaboradores do OpenStreetMap.") + "</i></p>"
                + "</body></html>";

        JOptionPane.showMessageDialog(parent, new JLabel(html),
                tr("Sobre — {0}", PLUGIN_NAME), JOptionPane.INFORMATION_MESSAGE);
    }

    /** Lê a versão (Plugin-Version) do manifesto do próprio .jar. */
    static synchronized String getVersion() {
        if (version == null) {
            version = "?";
            try {
                URL loc = AboutDialog.class.getProtectionDomain().getCodeSource().getLocation();
                try (JarFile jar = new JarFile(new File(loc.toURI()))) {
                    String v = jar.getManifest().getMainAttributes().getValue("Plugin-Version");
                    if (v != null) {
                        version = v;
                    }
                }
            } catch (Exception e) {
                // fica "?" se não conseguir ler
            }
        }
        return version;
    }

    private static String row(String label, String value) {
        return "<tr><td><b>" + label + "</b></td><td>" + value + "</td></tr>";
    }
}
