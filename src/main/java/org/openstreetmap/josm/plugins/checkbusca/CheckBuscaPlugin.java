// SPDX-License-Identifier: GPL-2.0-or-later
// Copyright (C) 2026 Raphael de Assis <raphael@umbraosm.com.br>
// Plugin checkBusca-Poi-Edi para o JOSM. Veja o arquivo LICENSE.
package org.openstreetmap.josm.plugins.checkbusca;

import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;

import org.openstreetmap.josm.actions.JosmAction;
import org.openstreetmap.josm.gui.MainApplication;
import org.openstreetmap.josm.plugins.Plugin;
import org.openstreetmap.josm.plugins.PluginInformation;
import org.openstreetmap.josm.tools.Shortcut;

/**
 * checkBusca-Poi-Edi.
 * Um único item em Ferramentas abre a busca de problemas em endereços, POIs e edificações (Brasil).
 */
public class CheckBuscaPlugin extends Plugin {

    private static final String PLUGIN_NAME = "checkBusca-Poi-Edi";

    private OverpassDialog overpassDialog;

    public CheckBuscaPlugin(PluginInformation info) {
        super(info);
        MainApplication.getMenu().toolsMenu.add(new SearchAction());
    }

    private final class SearchAction extends JosmAction {
        private static final long serialVersionUID = 1L;

        SearchAction() {
            super(PLUGIN_NAME, (String) null,
                    "Procura problemas em addr:*, telefone, site e nomes de POIs/edificações do Brasil (Overpass) e corrige no JOSM ou abre no iD",
                    Shortcut.registerShortcut("tools:checkbusca", "Ferramentas: " + PLUGIN_NAME,
                            KeyEvent.VK_C, Shortcut.ALT_CTRL_SHIFT),
                    false);
        }

        @Override
        public void actionPerformed(ActionEvent e) {
            if (overpassDialog == null) {
                overpassDialog = new OverpassDialog();
            }
            overpassDialog.setExtendedState(java.awt.Frame.NORMAL);
            overpassDialog.setVisible(true);
            overpassDialog.toFront();
        }

        @Override
        protected void updateEnabledState() {
            setEnabled(true);
        }
    }
}
