// SPDX-License-Identifier: GPL-2.0-or-later
// Copyright (C) 2026 Raphael de Assis <raphael@umbraosm.com.br>
// Plugin checkBusca-Poi-Edi para o JOSM. Veja o arquivo LICENSE.
package org.openstreetmap.josm.plugins.checkbusca;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;

import javax.swing.JProgressBar;

/** Barra de progresso em 3 cores: amarela ao começar, azul em 50% e verde em 100% (degradê). */
public class ColorProgressBar extends JProgressBar {
    private static final long serialVersionUID = 1L;
    static final Color BLUE = new Color(0x0B63C5);
    static final Color YELLOW = new Color(0xF2C200);
    static final Color GREEN = new Color(0x1B7F3B);

    public ColorProgressBar() {
        super(0, 100);
        setOpaque(false);
        setPreferredSize(new Dimension(200, 22));
    }

    @Override
    protected void paintComponent(Graphics g0) {
        Graphics2D g = (Graphics2D) g0.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        int w = getWidth();
        int h = getHeight();
        g.setColor(new Color(0xDDDDDD));
        g.fillRect(0, 0, w, h);
        double f = getMaximum() > getMinimum()
                ? (getValue() - getMinimum()) / (double) (getMaximum() - getMinimum()) : 0;
        f = Math.max(0, Math.min(1, f));
        int fill = (int) Math.round(w * f);
        if (fill > 0) {
            g.setPaint(new java.awt.LinearGradientPaint(0, 0, w, 0, new float[] {0f, 0.5f, 1f},
                    new Color[] {YELLOW, BLUE, GREEN}));
            g.fillRect(0, 0, fill, h);
        }
        if (isStringPainted() && getString() != null) {
            FontMetrics fm = g.getFontMetrics();
            int x = (w - fm.stringWidth(getString())) / 2;
            int y = (h - fm.getHeight()) / 2 + fm.getAscent();
            g.setColor(new Color(0, 0, 0, 160));
            g.drawString(getString(), x + 1, y + 1);
            g.setColor(Color.WHITE);
            g.drawString(getString(), x, y);
        }
        g.dispose();
    }
}
