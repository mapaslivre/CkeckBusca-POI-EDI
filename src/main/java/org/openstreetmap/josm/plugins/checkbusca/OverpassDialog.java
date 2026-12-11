// SPDX-License-Identifier: GPL-2.0-or-later
// Copyright (C) 2026 Raphael de Assis <raphael@umbraosm.com.br>
// Plugin checkBusca-Poi-Edi para o JOSM. Veja o arquivo LICENSE.
package org.openstreetmap.josm.plugins.checkbusca;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.File;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Future;

import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.UIManager;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.BorderFactory;
import javax.swing.ListSelectionModel;
import javax.swing.RowFilter;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.TableRowSorter;

import org.openstreetmap.josm.actions.AutoScaleAction;
import org.openstreetmap.josm.command.ChangePropertyCommand;
import org.openstreetmap.josm.command.Command;
import org.openstreetmap.josm.command.SequenceCommand;
import org.openstreetmap.josm.data.UndoRedoHandler;
import org.openstreetmap.josm.actions.downloadtasks.DownloadOsmTask;
import org.openstreetmap.josm.actions.downloadtasks.DownloadParams;
import org.openstreetmap.josm.gui.io.DownloadPrimitivesWithReferrersTask;
import org.openstreetmap.josm.data.Bounds;
import org.openstreetmap.josm.data.osm.DataSet;
import org.openstreetmap.josm.data.osm.OsmPrimitive;
import org.openstreetmap.josm.data.osm.OsmPrimitiveType;
import org.openstreetmap.josm.data.osm.PrimitiveId;
import org.openstreetmap.josm.data.osm.SimplePrimitiveId;
import org.openstreetmap.josm.gui.MainApplication;
import org.openstreetmap.josm.spi.preferences.Config;
import org.openstreetmap.josm.tools.OpenBrowser;
import java.util.Map.Entry;

/**
 * checkBusca-Poi-Edi: procura problemas de endereço (addr:*), telefone, site e nome de POIs/edificações no Brasil, por estado, município ou bairro, usando o
 * Overpass, sem baixar dados antes. A correção é feita no JOSM ou no iD, a partir das linhas do resultado.
 * É um JFrame (e não JDialog) para ter botões de minimizar e maximizar.
 */
public class OverpassDialog extends JFrame {

    private static final long serialVersionUID = 1L;
    private static final String TITLE = "checkBusca-Poi-Edi";
    private static final String[] COLUMNS = {
        "Status", "Problema", "Região", "Objeto (id)", "Valor atual", "Novo valor sugerido", "Observação", "Local"};
    private static final String ALL_STATES = "Todos os estados";
    private static final String ALL_KINDS = "Todos os problemas";
    private static final String[] STATUS_FILTERS = {"Pendentes", "Corrigidas", "Ignoradas", "Todas"};
    private static final int CONFIRM_DOWNLOAD_ABOVE = 300;
    /** No CheckBusca qualquer consulta pode rodar bairro a bairro. */
    private static final java.util.function.Predicate<OverpassSearch.Query> SPLIT_QUERY = q -> true;

    private final ResultsModel model = new ResultsModel();
    private final JTable table = new JTable(model);
    private final transient TableRowSorter<ResultsModel> sorter = new TableRowSorter<>(model);
    private final JLabel status = new JLabel("Escolha a região e clique em Buscar.");
    private final JLabel counters = new JLabel(" ");
    private final JComboBox<String> ufBox = new JComboBox<>();
    private final JTextField muniField = new JTextField(16);
    private final JTextField bairroField = new JTextField(14);
    private final JCheckBox splitMissing = new JCheckBox("Dividir o município por bairros (ou em partes, se não houver bairros) – consultas mais leves, porém mais lentas", false);
    private final JSpinner capSpinner = new JSpinner(new SpinnerNumberModel(2000, 100, 50000, 500));
    private final JTextField endpointField = new JTextField(OverpassSearch.DEFAULT_ENDPOINT, 20);
    private final transient Map<OverpassSearch.Query, JCheckBox> checks = new EnumMap<>(OverpassSearch.Query.class);
    private final JComboBox<String> kindFilter = new JComboBox<>();
    private final JComboBox<String> statusFilter = new JComboBox<>(STATUS_FILTERS);
    private final JTextField textFilter = new JTextField(16);
    private final JButton searchBtn = new JButton("\u25B6  BUSCAR");
    private final JCheckBox autoCnefe = new JCheckBox("Abrir o CNEFE ao selecionar uma linha");
    private final JButton cancelBtn = new JButton("Cancelar");
    private final JLabel banner = new JLabel(" ");
    private final ColorProgressBar progress = new ColorProgressBar();
    private final JPanel progressPanel = new JPanel(new BorderLayout(0, 3));
    private final transient List<JButton> searchButtons = new ArrayList<>();
    private transient SearchWorker worker;
    private transient StatusStore store;

    public OverpassDialog() {
        super(TITLE + " – Endereços, POIs e edificações (Brasil)");
        setLayout(new BorderLayout(6, 6));
        store = StatusStore.load(userDir().resolve("status.properties"));

        muniField.setToolTipText("Opcional; nome exato do município (só com um estado escolhido), ex.: Condado");
        ufBox.addItem(ALL_STATES);
        for (String uf : OverpassSearch.UFS) {
            ufBox.addItem(uf);
        }
        ufBox.addActionListener(e -> updateMunicipalityField());
        cancelBtn.setEnabled(false);

        // ---- linha 0: estado / município (esquerda) e BUSCAR em destaque (direita)
        JPanel row0 = new JPanel(new BorderLayout(8, 0));
        JPanel region = flow();
        region.add(new JLabel("Estado:"));
        region.add(ufBox);
        region.add(new JLabel("Município:"));
        region.add(muniField);
        region.add(new JLabel("Máx. por consulta:"));
        region.add(capSpinner);
        region.add(new JLabel("Servidor Overpass:"));
        region.add(endpointField);
        highlight(searchBtn, new Color(0x1B7F3B), 16, 40);
        searchButtons.add(searchBtn);
        JPanel go = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 2));
        go.add(searchBtn);
        go.add(cancelBtn);
        JButton aboutBtn = new JButton("Sobre");
        aboutBtn.setToolTipText("Dados do plugin, desenvolvedor e licença");
        aboutBtn.addActionListener(e -> AboutDialog.show(this));
        go.add(aboutBtn);
        row0.add(region, BorderLayout.CENTER);
        row0.add(go, BorderLayout.EAST);

        // ---- consultas: ocupam toda a largura da janela, lado a lado, quebrando em linhas de 4
        JPanel queryPanel = new JPanel(new GridLayout(0, 4, 8, 2));
        queryPanel.setBorder(BorderFactory.createTitledBorder("Consultas de QA – marque o que buscar"));
        for (OverpassSearch.Query q : OverpassSearch.Query.values()) {
            boolean on = q != OverpassSearch.Query.NO_STREET;
            JCheckBox cb = new JCheckBox(q.getLabel(), on);
            checks.put(q, cb);
            queryPanel.add(cb);
        }

        // ---- linha 5: filtros
        kindFilter.addItem(ALL_KINDS);
        for (AddrKind k : AddrKind.values()) {
            kindFilter.addItem(k.getLabel());
        }
        statusFilter.setSelectedIndex(0); // Pendentes
        JPanel row5 = flow();
        row5.add(new JLabel("Filtrar:"));
        row5.add(kindFilter);
        row5.add(statusFilter);
        row5.add(new JLabel("Texto:"));
        row5.add(textFilter);

        // ---- recorte por bairro
        JPanel splitRow = flow();
        splitRow.add(new JLabel("Bairro (opcional, restringe todas as consultas):"));
        splitRow.add(bairroField);
        splitRow.add(splitMissing);
        bairroField.setToolTipText("Nome exato de um bairro com limite no OSM (admin_level 9 ou 10); só com município");
        splitMissing.setToolTipText("Cada consulta roda bairro a bairro; sem bairros delimitados, em partes de ~5 km. "
                + "Objetos fora de qualquer bairro delimitado não entram: desmarque para uma consulta única.");

        // ---- ações
        JButton open = new JButton("Abrir no JOSM");
        JButton openId = new JButton("Abrir no iD");
        JButton cnefe = new JButton("Ver no CNEFE (faces)");
        JButton dlSel = new JButton("Baixar selecionadas");
        JButton dlAll = new JButton("Baixar todas (filtradas)");
        JButton copy = new JButton("Copiar sugestão");
        JButton fixCep = new JButton("Aplicar correção (selecionadas)");
        JButton fixed = new JButton("Marcar corrigida");
        JButton ignore = new JButton("Ignorar");
        JButton reopen = new JButton("Reabrir");
        JButton csv = new JButton("Exportar CSV");
        highlight(cnefe, new Color(0x0B63C5), 13, 30);
        highlight(fixCep, new Color(0xC25E00), 13, 30);
        JButton selAllBtn = new JButton("Selecionar todos os resultados");
        highlight(selAllBtn, new Color(0x0B63C5), 13, 30);
        selAllBtn.setToolTipText("Seleciona todas as linhas da consulta (depois dos filtros) para corrigir em lote");
        selAllBtn.addActionListener(e -> {
            table.selectAll();
            status.setText(table.getSelectedRowCount() + " linha(s) selecionada(s).");
        });
        cnefe.setToolTipText("Abre a camada de faces do CNEFE no mesmo ponto do objeto selecionado, para conferir o nome da rua");
        fixCep.setToolTipText("Corrige as linhas selecionadas (1 ou várias): baixa os objetos, mostra no mapa e abre a janela de revisão; só depois de você confirmar as correções são aplicadas");
        JPanel row6 = flow();
        for (JComponent b : new JComponent[] {open, openId, cnefe, autoCnefe, dlSel, dlAll}) {
            row6.add(b);
        }
        JPanel row7 = flow();
        for (JComponent b : new JComponent[] {copy, selAllBtn, fixCep, fixed, ignore, reopen, csv}) {
            row7.add(b);
        }

        JPanel rows = new JPanel();
        rows.setLayout(new BoxLayout(rows, BoxLayout.Y_AXIS));
        for (JPanel r : new JPanel[] {row0, queryPanel, splitRow, row5, row6, row7}) {
            r.setAlignmentX(LEFT_ALIGNMENT);
            rows.add(r);
        }
        banner.setOpaque(true);
        banner.setForeground(Color.WHITE);
        banner.setBorder(BorderFactory.createEmptyBorder(6, 10, 6, 10));
        progress.setStringPainted(true);
        progressPanel.add(banner, BorderLayout.NORTH);
        progressPanel.add(progress, BorderLayout.SOUTH);
        progressPanel.setVisible(false);
        JPanel infoText = new JPanel(new BorderLayout());
        infoText.add(counters, BorderLayout.NORTH);
        infoText.add(status, BorderLayout.SOUTH);
        JPanel info = new JPanel(new BorderLayout());
        info.add(infoText, BorderLayout.CENTER);
        JPanel top = new JPanel(new BorderLayout());
        top.add(progressPanel, BorderLayout.NORTH);
        top.add(rows, BorderLayout.CENTER);
        top.add(info, BorderLayout.SOUTH);

        table.setRowSorter(sorter);
        table.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
        int[] widths = {80, 170, 80, 110, 240, 240, 260, 150};
        for (int c = 0; c < widths.length; c++) {
            table.getColumnModel().getColumn(c).setPreferredWidth(widths[c]);
        }
        table.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2) {
                    openInJosm();
                }
            }
        });

        searchBtn.addActionListener(e -> startSearch());
        cancelBtn.addActionListener(e -> {
            if (worker != null) {
                worker.cancel(true);
            }
        });
        open.addActionListener(e -> openInJosm());
        openId.addActionListener(e -> openInId());
        cnefe.addActionListener(e -> openInCnefe());
        fixCep.addActionListener(e -> fixBatch(false));
        table.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting() && autoCnefe.isSelected() && table.getSelectedRowCount() == 1) {
                openInCnefe();
            }
        });
        dlSel.addActionListener(e -> downloadRows(selectedRows()));
        dlAll.addActionListener(e -> downloadRows(visibleRows()));
        copy.addActionListener(e -> copySuggestions());
        fixed.addActionListener(e -> markSelected(StatusStore.Status.FIXED));
        ignore.addActionListener(e -> markSelected(StatusStore.Status.IGNORED));
        reopen.addActionListener(e -> markSelected(StatusStore.Status.PENDING));
        csv.addActionListener(e -> exportCsv());

        kindFilter.addActionListener(e -> applyFilter());
        statusFilter.addActionListener(e -> applyFilter());
        textFilter.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                applyFilter();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                applyFilter();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                applyFilter();
            }
        });

        add(top, BorderLayout.NORTH);
        add(new JScrollPane(table), BorderLayout.CENTER);
        updateMunicipalityField();
        applyFilter();
        setPreferredSize(new Dimension(1300, 720));
        pack();
        setLocationRelativeTo(MainApplication.getMainFrame());
    }

    /** Botão em destaque: cor de fundo, texto branco em negrito e altura maior. */
    private static void highlight(JButton b, Color bg, float fontSize, int height) {
        b.setBackground(bg);
        b.setForeground(Color.WHITE);
        b.setOpaque(true);
        b.setFont(b.getFont().deriveFont(Font.BOLD, fontSize));
        b.setFocusPainted(false);
        b.setPreferredSize(new Dimension(Math.max(b.getPreferredSize().width + 20, 130), height));
    }

    private static JPanel flow() {
        return new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
    }

    // ------------------------------------------------------------------ pasta de dados do plugin

    /** Pasta de dados do plugin (abreviações do usuário e status das ocorrências). */
    private static Path userDir() {
        try {
            File base = Config.getDirs().getUserDataDirectory(false);
            return new File(new File(base, "plugins"), "checkbusca").toPath();
        } catch (RuntimeException ex) {
            return new File(System.getProperty("user.home"), ".checkbusca").toPath();
        }
    }

    /** O município só vale quando um estado específico está escolhido. */
    private void updateMunicipalityField() {
        boolean oneState = !ALL_STATES.equals(ufBox.getSelectedItem());
        muniField.setEnabled(oneState);
        bairroField.setEnabled(oneState);
        splitMissing.setEnabled(oneState);
        if (!oneState) {
            muniField.setText("");
            bairroField.setText("");
        }
    }

    // ------------------------------------------------------------------ busca

    private void startSearch() {
        List<OverpassSearch.Query> queries = new ArrayList<>();
        for (Map.Entry<OverpassSearch.Query, JCheckBox> e : checks.entrySet()) {
            if (e.getValue().isSelected() && e.getValue().isEnabled()) {
                queries.add(e.getKey());
            }
        }
        if (queries.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Marque pelo menos uma consulta.", TITLE,
                    JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        String sel = (String) ufBox.getSelectedItem();
        List<String> ufs = new ArrayList<>();
        String muni = "";
        String bairro = "";
        if (ALL_STATES.equals(sel)) {
            Collections.addAll(ufs, OverpassSearch.UFS);
        } else {
            ufs.add(sel);
            muni = muniField.getText().trim();
            bairro = muni.isEmpty() ? "" : bairroField.getText().trim();
            if (muni.isEmpty() && !bairroField.getText().trim().isEmpty()) {
                status.setText("O bairro só vale junto com o município; ignorado.");
            }
        }
        model.clear();
        updateCounters();
        worker = new SearchWorker(ufs, muni, bairro, splitMissing.isSelected() && !muni.isEmpty(), queries,
                ((Number) capSpinner.getValue()).intValue(), endpointField.getText().trim());
        setBusy(true);
        worker.execute();
    }

    /** Durante a busca, os botões de busca ficam desligados (evita duas buscas ao mesmo tempo). */
    private void setBusy(boolean busy) {
        for (JButton b : searchButtons) {
            b.setEnabled(!busy);
        }
        cancelBtn.setEnabled(busy);
        if (!busy) {
            highlightRunning(null);
        }
    }

    private void showBanner(String html, Color bg) {
        banner.setText("<html>" + html + "</html>");
        banner.setBackground(bg);
        progressPanel.setVisible(true);
        progressPanel.revalidate();
    }

    /** Destaca na lista a consulta que está rodando (fundo amarelo, negrito). */
    private void highlightRunning(OverpassSearch.Query running) {
        for (Map.Entry<OverpassSearch.Query, JCheckBox> e : checks.entrySet()) {
            JCheckBox cb = e.getValue();
            boolean on = e.getKey() == running;
            cb.setFont(cb.getFont().deriveFont(on ? Font.BOLD : Font.PLAIN));
            cb.setOpaque(on);
            cb.setBackground(on ? new Color(0xFFE082) : UIManager.getColor("CheckBox.background"));
            cb.repaint();
        }
    }

    private static String html(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    private final class SearchWorker extends SwingWorker<Void, OverpassSearch.Row> {
        private final List<String> ufs;
        private final String muni;
        private final String bairro;
        private final boolean split;
        private final List<OverpassSearch.Query> queries;
        private final int cap;
        private final String endpoint;
        private final String itemsText;
        private final Set<String> seen = new HashSet<>();
        private final List<String> errors = new ArrayList<>();
        private int truncated;
        private int step;
        private int totalSteps;
        private int doneSteps;
        private final java.util.Map<String, List<OverpassSearch.Slice>> sliceCache = new java.util.HashMap<>();

        SearchWorker(List<String> ufs, String muni, String bairro, boolean split, List<OverpassSearch.Query> queries,
                     int cap, String endpoint) {
            this.ufs = ufs;
            this.muni = muni;
            this.bairro = bairro;
            this.split = split;
            this.queries = queries;
            this.cap = cap;
            this.endpoint = endpoint;
            StringBuilder it = new StringBuilder();
            for (OverpassSearch.Query q : queries) {
                it.append(it.length() == 0 ? "" : " · ").append(q.getLabel());
            }
            this.itemsText = it.toString();
        }

        @Override
        protected Void doInBackground() throws Exception {
            totalSteps = ufs.size() * queries.size();
            int ui = 0;
            for (String uf : ufs) {
                ui++;
                int qi = 0;
                for (OverpassSearch.Query query : queries) {
                    qi++;
                    if (isCancelled()) {
                        return null;
                    }
                    List<OverpassSearch.Slice> slices = new ArrayList<>();
                    if (!bairro.isEmpty()) {
                        slices.add(OverpassSearch.Slice.neighbourhood(bairro));
                    } else if (split && SPLIT_QUERY.test(query)) {
                        showSearching(uf, ui, query, qi, null, 0, 0, "procurando os bairros…");
                        slices = sliceCache.computeIfAbsent(uf, this::sliceMunicipalitySafe);
                    }
                    if (slices.isEmpty()) {
                        slices.add(null);
                    }
                    totalSteps += slices.size() - 1;
                    int si = 0;
                    for (OverpassSearch.Slice slice : slices) {
                        si++;
                        if (isCancelled()) {
                            return null;
                        }
                        runOne(uf, query, slice, slices.size(), ui, qi, si);
                        Thread.sleep(2000L);
                    }
                }
            }
            return null;
        }

        private void showSearching(String uf, int ui, OverpassSearch.Query query, int qi,
                                   OverpassSearch.Slice slice, int si, int of, String extra) {
            final int done = doneSteps;
            final int total = Math.max(totalSteps, 1);
            SwingUtilities.invokeLater(() -> {
                StringBuilder where = new StringBuilder("Estado <b>").append(uf).append("</b>");
                if (ufs.size() > 1) {
                    where.append(" (").append(ufs.indexOf(uf) + 1).append(" de ").append(ufs.size()).append(')');
                }
                if (!muni.isEmpty()) {
                    where.append(" · Município <b>").append(html(muni)).append("</b>");
                }
                if (!bairro.isEmpty()) {
                    where.append(" · Bairro <b>").append(html(bairro)).append("</b>");
                }
                StringBuilder msg = new StringBuilder("<span style='font-size:14pt'><b>▶ PESQUISANDO…</b></span><br>")
                        .append(where).append(" · Consulta <b>").append(html(query.getLabel())).append("</b> (")
                        .append(qi).append(" de ").append(queries.size()).append(')');
                if (slice != null) {
                    msg.append(" · <b>").append(html(slice.label)).append("</b> (").append(si).append('/').append(of).append(')');
                }
                if (extra != null) {
                    msg.append(" · ").append(extra);
                }
                msg.append("<br><small>Itens desta busca: ").append(html(itemsText)).append("</small>");
                showBanner(msg.toString(), new Color(0x0B63C5));
                progress.setMaximum(total);
                progress.setValue(Math.min(done, total));
                progress.setString(done + " de " + total + " consulta(s) concluída(s)");
                highlightRunning(query);
            });
        }

        private List<OverpassSearch.Slice> sliceMunicipalitySafe(String uf) {
            try {
                return new ArrayList<>(sliceMunicipality(uf));
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                return new ArrayList<>();
            }
        }

        /** Bairros do município; se não houver, partes retangulares; se nada der certo, consulta única. */
        private List<OverpassSearch.Slice> sliceMunicipality(String uf) throws InterruptedException {
            List<OverpassSearch.Slice> out = new ArrayList<>();
            try {
                setStatus("Procurando os bairros de " + muni + "…");
                for (String name : OverpassSearch.listNeighbourhoods(endpoint, uf, muni)) {
                    out.add(OverpassSearch.Slice.neighbourhood(name));
                }
                if (out.isEmpty()) {
                    Thread.sleep(2000L);
                    setStatus("Sem bairros delimitados em " + muni + ": dividindo o município em partes…");
                    double[] bb = OverpassSearch.municipalityBounds(endpoint, uf, muni);
                    if (bb != null) {
                        out.addAll(OverpassSearch.tiles(bb));
                    }
                }
                Thread.sleep(2000L);
            } catch (IOException ex) {
                errors.add(uf + "/divisão: " + ex.getMessage());
            }
            return out;
        }

        private void runOne(String uf, OverpassSearch.Query query, OverpassSearch.Slice slice, int of,
                            int ui, int qi, int si) throws InterruptedException {
            step++;
            showSearching(uf, ui, query, qi, slice, si, of, null);
            setStatus(String.format("Consultando %s – %s%s (consulta %d)…", uf, query.getLabel(),
                    slice == null ? "" : " – " + slice.label + " [" + of + " no total]", step));
            try {
                String csv = OverpassSearch.fetch(endpoint, OverpassSearch.buildQuery(uf, muni, query, cap, slice));
                List<OverpassSearch.Row> rows = OverpassSearch.parseCsv(csv, uf, query);
                if (csv.split("\n").length >= cap) {
                    truncated++;
                }
                List<OverpassSearch.Row> fresh = new ArrayList<>();
                for (OverpassSearch.Row r : rows) {
                    // a mesma via pode aparecer com problemas diferentes em consultas diferentes
                    if (seen.add(r.type + r.id + ":" + r.verdict.kind)) {
                        fresh.add(r);
                    }
                }
                publish(fresh.toArray(new OverpassSearch.Row[0]));
            } catch (IOException ex) {
                errors.add(uf + "/" + query.getLabel() + (slice == null ? "" : "/" + slice.label) + ": " + ex.getMessage());
            } finally {
                doneSteps++;
            }
        }

        private void setStatus(String text) {
            SwingUtilities.invokeLater(() -> status.setText(text));
        }

        @Override
        protected void process(List<OverpassSearch.Row> chunks) {
            model.addAll(chunks);
            updateCounters();
        }

        @Override
        protected void done() {
            setBusy(false);
            StringBuilder sb = new StringBuilder();
            sb.append(isCancelled() ? "Busca cancelada. " : "Busca concluída. ");
            sb.append(model.getRowCount()).append(" ocorrência(s).");
            if (truncated > 0) {
                sb.append(" Em ").append(truncated)
                        .append(" consulta(s) o limite foi atingido (resultado parcial): aumente o limite ou filtre por município.");
            }
            if (!errors.isEmpty()) {
                sb.append(" Falhas: ").append(errors.size()).append(" (").append(errors.get(0)).append(')');
            }
            status.setText(sb.toString());
            boolean bad = isCancelled() || !errors.isEmpty() || truncated > 0;
            showBanner("<span style='font-size:14pt'><b>" + (isCancelled() ? "■ BUSCA CANCELADA" : "✔ BUSCA CONCLUÍDA")
                    + "</b></span> – " + model.getRowCount() + " ocorrência(s)"
                    + (truncated > 0 ? " · resultado parcial em " + truncated + " consulta(s)" : "")
                    + (errors.isEmpty() ? "" : " · " + errors.size() + " falha(s)")
                    + "<br><small>Itens desta busca: " + html(itemsText) + "</small>",
                    isCancelled() ? new Color(0xC25E00) : bad ? new Color(0x9A6B00) : new Color(0x1B7F3B));
            progress.setValue(progress.getMaximum());
            progress.setString("concluído");
            updateCounters();
        }
    }

    // ------------------------------------------------------------------ filtro e contadores

    private void applyFilter() {
        final String kindSel = (String) kindFilter.getSelectedItem();
        final int statusIdx = statusFilter.getSelectedIndex();
        final String text = textFilter.getText().trim().toLowerCase(Locale.ROOT);
        sorter.setRowFilter(new RowFilter<ResultsModel, Integer>() {
            @Override
            public boolean include(Entry<? extends ResultsModel, ? extends Integer> entry) {
                OverpassSearch.Row r = entry.getModel().get(entry.getIdentifier());
                if (!ALL_KINDS.equals(kindSel) && !r.verdict.kind.getLabel().equals(kindSel)) {
                    return false;
                }
                StatusStore.Status st = store.get(r.statusId(), r.verdict.kind);
                if (statusIdx == 0 && st != StatusStore.Status.PENDING) {
                    return false;
                }
                if (statusIdx == 1 && st != StatusStore.Status.FIXED) {
                    return false;
                }
                if (statusIdx == 2 && st != StatusStore.Status.IGNORED) {
                    return false;
                }
                if (text.isEmpty()) {
                    return true;
                }
                String hay = (r.shortId() + " " + r.uf + " " + r.verdict.current + " "
                        + r.verdict.display() + " "
                        + (r.verdict.note == null ? "" : r.verdict.note)).toLowerCase(Locale.ROOT);
                return hay.contains(text);
            }
        });
        updateCounters();
    }

    /** Mostrando X de Y; totais por status e, entre as pendentes, por tipo de problema. */
    private void updateCounters() {
        int total = model.getRowCount();
        int pending = 0;
        int fixed = 0;
        int ignored = 0;
        Map<AddrKind, Integer> byKind = new EnumMap<>(AddrKind.class);
        for (int i = 0; i < total; i++) {
            OverpassSearch.Row r = model.get(i);
            StatusStore.Status st = store.get(r.statusId(), r.verdict.kind);
            if (st == StatusStore.Status.FIXED) {
                fixed++;
            } else if (st == StatusStore.Status.IGNORED) {
                ignored++;
            } else {
                pending++;
                byKind.merge(r.verdict.kind, 1, Integer::sum);
            }
        }
        StringBuilder sb = new StringBuilder("<html>Mostrando <b>").append(table.getRowCount())
                .append("</b> de <b>").append(total).append("</b> &nbsp;|&nbsp; pendentes: <b>").append(pending)
                .append("</b> &nbsp;|&nbsp; corrigidas: <b>").append(fixed)
                .append("</b> &nbsp;|&nbsp; ignoradas: <b>").append(ignored).append("</b>");
        if (!byKind.isEmpty()) {
            sb.append(" &nbsp;|&nbsp; pendentes por tipo:");
            for (Map.Entry<AddrKind, Integer> e : byKind.entrySet()) {
                sb.append(" ").append(e.getKey().getLabel()).append(" <b>").append(e.getValue()).append("</b>;");
            }
        }
        counters.setText(sb.append("</html>").toString());
    }

    // ------------------------------------------------------------------ seleção

    private List<OverpassSearch.Row> selectedRows() {
        List<OverpassSearch.Row> list = new ArrayList<>();
        for (int viewRow : table.getSelectedRows()) {
            list.add(model.get(table.convertRowIndexToModel(viewRow)));
        }
        return list;
    }

    /** Linhas visíveis (depois dos filtros). */
    private List<OverpassSearch.Row> visibleRows() {
        List<OverpassSearch.Row> list = new ArrayList<>();
        for (int viewRow = 0; viewRow < table.getRowCount(); viewRow++) {
            list.add(model.get(table.convertRowIndexToModel(viewRow)));
        }
        return list;
    }

    // ------------------------------------------------------------------ copiar e marcar

    private void copySuggestions() {
        List<String> parts = new ArrayList<>();
        for (OverpassSearch.Row r : selectedRows()) {
            if (!r.verdict.copyText().trim().isEmpty()) {
                parts.add(r.verdict.copyText().trim());
            }
        }
        if (parts.isEmpty()) {
            status.setText("Nenhuma sugestão nas linhas selecionadas (algumas ocorrências precisam do nome real da rua).");
            return;
        }
        Toolkit.getDefaultToolkit().getSystemClipboard()
                .setContents(new StringSelection(String.join("\n", parts)), null);
        status.setText(parts.size() + " sugestão(ões) copiada(s) para a área de transferência.");
    }

    private void markSelected(StatusStore.Status newStatus) {
        List<OverpassSearch.Row> sel = selectedRows();
        if (sel.isEmpty()) {
            status.setText("Selecione uma ou mais linhas.");
            return;
        }
        for (OverpassSearch.Row r : sel) {
            store.set(r.statusId(), r.verdict.kind, newStatus);
        }
        try {
            store.save();
            status.setText(sel.size() + " ocorrência(s) marcada(s) como " + newStatus.getLabel().toLowerCase(Locale.ROOT)
                    + ". A marca fica salva e vale nas próximas buscas.");
        } catch (IOException ex) {
            status.setText("Marcadas, mas não foi possível salvar o arquivo de status: " + ex.getMessage());
        }
        model.fireTableDataChanged();
        applyFilter();
    }

    // ------------------------------------------------------------------ abrir nos editores

    /** Baixa a área ao redor da via (1ª linha selecionada) para o JOSM e a seleciona. */
    private void openInJosm() {
        List<OverpassSearch.Row> sel = selectedRows();
        if (sel.isEmpty()) {
            return;
        }
        final OverpassSearch.Row r = sel.get(0);
        if (Double.isNaN(r.lat) || Double.isNaN(r.lon)) {
            JOptionPane.showMessageDialog(this, "Esta via não tem coordenadas no resultado.", TITLE,
                    JOptionPane.WARNING_MESSAGE);
            return;
        }
        double d = 0.0015;
        Bounds bounds = new Bounds(r.lat - d, r.lon - d, r.lat + d, r.lon + d);
        boolean newLayer = MainApplication.getLayerManager().getEditLayer() == null;
        DownloadOsmTask task = new DownloadOsmTask();
        final Future<?> future = task.download(new DownloadParams().withNewLayer(newLayer), bounds, null);
        status.setText("Baixando a área de " + r.type + " " + r.id + "…");
        Thread waiter = new Thread(() -> {
            try {
                future.get();
            } catch (Exception ex) {
                return;
            }
            SwingUtilities.invokeLater(() -> selectRows(Collections.singletonList(r)));
        }, "checkbusca-open");
        waiter.setDaemon(true);
        waiter.start();
    }

    /** Baixa de uma vez as vias das linhas indicadas (com os nós) e as seleciona no JOSM. */
    private void downloadRows(List<OverpassSearch.Row> rows) {
        if (rows.isEmpty()) {
            status.setText("Nenhuma linha para baixar (selecione linhas ou ajuste o filtro).");
            return;
        }
        if (rows.size() > CONFIRM_DOWNLOAD_ABOVE) {
            int ans = JOptionPane.showConfirmDialog(this,
                    "Baixar " + rows.size() + " objetos de uma vez? Pode demorar e deixar o JOSM pesado.",
                    TITLE, JOptionPane.OK_CANCEL_OPTION, JOptionPane.QUESTION_MESSAGE);
            if (ans != JOptionPane.OK_OPTION) {
                return;
            }
        }
        final List<OverpassSearch.Row> toSelect = new ArrayList<>(rows);
        status.setText("Baixando " + rows.size() + " objeto(s)…");
        downloadThen(rows, () -> selectRows(toSelect));
    }

    /**
     * Baixa os objetos indicados (nós e vias completos; relações sem os membros) e, no fim, roda a ação na
     * thread do Swing. A ação roda mesmo se parte do download falhar; ela deve checar o que chegou.
     */
    private void downloadThen(List<OverpassSearch.Row> rows, Runnable after) {
        List<PrimitiveId> full = new ArrayList<>();
        List<PrimitiveId> rels = new ArrayList<>();
        Set<String> unique = new HashSet<>();
        for (OverpassSearch.Row r : rows) {
            if (!unique.add(r.type + r.id)) {
                continue;
            }
            if ("relation".equals(r.type)) {
                rels.add(new SimplePrimitiveId(r.id, OsmPrimitiveType.RELATION));
            } else {
                full.add(new SimplePrimitiveId(r.id,
                        "node".equals(r.type) ? OsmPrimitiveType.NODE : OsmPrimitiveType.WAY));
            }
        }
        boolean newLayer = MainApplication.getLayerManager().getEditLayer() == null;
        final List<Future<?>> futures = new ArrayList<>();
        if (!full.isEmpty()) {
            futures.add(MainApplication.worker.submit(
                    new DownloadPrimitivesWithReferrersTask(newLayer, full, false, true, null, null)));
            newLayer = false;
        }
        if (!rels.isEmpty()) {
            futures.add(MainApplication.worker.submit(
                    new DownloadPrimitivesWithReferrersTask(newLayer, rels, false, false, null, null)));
        }
        Thread waiter = new Thread(() -> {
            for (Future<?> f : futures) {
                try {
                    f.get();
                } catch (Exception ex) {
                    final String why = String.valueOf(ex.getMessage());
                    SwingUtilities.invokeLater(() -> {
                        status.setText("Falha ao baixar os objetos: " + why);
                        JOptionPane.showMessageDialog(OverpassDialog.this, "Não foi possível baixar os objetos do OSM:\n" + why,
                                TITLE, JOptionPane.ERROR_MESSAGE);
                    });
                    return;
                }
            }
            SwingUtilities.invokeLater(after);
        }, "checkbusca-download");
        waiter.setDaemon(true);
        waiter.start();
    }

    private static OsmPrimitiveType typeOf(OverpassSearch.Row r) {
        return "node".equals(r.type) ? OsmPrimitiveType.NODE
                : "relation".equals(r.type) ? OsmPrimitiveType.RELATION : OsmPrimitiveType.WAY;
    }

    private void selectRows(List<OverpassSearch.Row> rows) {
        DataSet ds = MainApplication.getLayerManager().getEditDataSet();
        if (ds == null) {
            status.setText("Nenhuma camada de dados ativa após o download.");
            return;
        }
        List<OsmPrimitive> found = new ArrayList<>();
        for (OverpassSearch.Row r : rows) {
            OsmPrimitive p = ds.getPrimitiveById(r.id, typeOf(r));
            if (p != null && !found.contains(p)) {
                found.add(p);
            }
        }
        if (found.isEmpty()) {
            status.setText("Nenhum objeto encontrado após o download (podem ter sido alteradas ou apagadas).");
            return;
        }
        ds.setSelected(found);
        AutoScaleAction.zoomTo(found);
        status.setText(found.size() + " objeto(s) selecionado(s) no JOSM. Corrija as tags (use \"Copiar sugestão\" ou \"Aplicar correção (selecionadas)\") e "
                + "marque a linha como corrigida.");
    }

    private void openInId() {
        List<OverpassSearch.Row> sel = selectedRows();
        if (sel.isEmpty()) {
            return;
        }
        OpenBrowser.displayUrl("https://www.openstreetmap.org/edit?editor=id&" + sel.get(0).type + "=" + sel.get(0).id);
    }

    /** Abre a camada de faces do CNEFE no ponto do objeto selecionado (1ª linha). */
    private void openInCnefe() {
        List<OverpassSearch.Row> sel = selectedRows();
        if (sel.isEmpty()) {
            status.setText("Selecione uma linha para ver no CNEFE.");
            return;
        }
        OverpassSearch.Row r = sel.get(0);
        if (Double.isNaN(r.lat) || Double.isNaN(r.lon)) {
            status.setText("Este objeto não tem coordenadas no resultado.");
            return;
        }
        OpenBrowser.displayUrl(CnefeLink.url(r.lat, r.lon));
        status.setText("CNEFE (faces) aberto em " + r.shortId() + " – confira o nome da rua no mapa de faces.");
    }

    // ------------------------------------------------------------------ correção em lote

    /** Corrige as linhas selecionadas (ou todas, com {@code all}); abre a revisão no mapa antes de aplicar. */
    private void fixBatch(boolean all) {
        if (all) {
            table.selectAll();
        }
        List<OverpassSearch.Row> source = selectedRows();
        if (source.isEmpty()) {
            status.setText("Selecione linhas na tabela (ou use \"Selecionar todos os resultados\").");
            return;
        }
        final List<OverpassSearch.Row> todo = new ArrayList<>();
        Map<AddrKind, Integer> byKind = new EnumMap<>(AddrKind.class);
        for (OverpassSearch.Row r : source) {
            if (r.verdict.hasFix() && !r.verdict.sourceKey.isEmpty()
                    && store.get(r.statusId(), r.verdict.kind) != StatusStore.Status.FIXED) {
                todo.add(r);
                byKind.merge(r.verdict.kind, 1, Integer::sum);
            }
        }
        final int noFix = source.size() - todo.size();
        if (todo.isEmpty()) {
            // sem sugestão automática (ex.: texto no número): ao menos abre os objetos no JOSM para corrigir à mão
            if (JOptionPane.showConfirmDialog(this, "As " + source.size() + " linha(s) selecionada(s) não têm correção "
                    + "automática (ou já foram corrigidas).\n\nBaixar e selecionar esses objetos no JOSM para corrigir à mão?",
                    TITLE, JOptionPane.OK_CANCEL_OPTION, JOptionPane.QUESTION_MESSAGE) == JOptionPane.OK_OPTION) {
                status.setText("Baixando " + source.size() + " objeto(s)…");
                downloadThen(source, () -> selectRows(source));
            }
            return;
        }
        StringBuilder msg = new StringBuilder("Aplicar o valor sugerido em ").append(todo.size())
                .append(" objeto(s)?\n\n");
        for (Entry<AddrKind, Integer> e : byKind.entrySet()) {
            msg.append("  • ").append(e.getKey().getLabel()).append(": ").append(e.getValue()).append('\n');
        }
        if (byKind.containsKey(AddrKind.HN_SN)) {
            msg.append("\nNúmero s/n: addr:housenumber será removido e nohousenumber=yes adicionado.");
        }
        if (byKind.containsKey(AddrKind.CEP_SEVEN)) {
            msg.append("\nCEP de 7 dígitos recebe um zero à esquerda (1310100 → 01310-100): confira antes.");
        }
        if (byKind.containsKey(AddrKind.WEBSITE)) {
            msg.append("\nSites sem esquema recebem https:// (confira se o site responde assim).");
        }
        if (byKind.containsKey(AddrKind.NAME_UPPER)) {
            msg.append("\nNomes de POI em maiúsculas viram Título: revise siglas e marcas (LTDA, SA, KFC…).");
        }
        if (noFix > 0) {
            msg.append("\n\n").append(noFix).append(" linha(s) sem correção automática serão só selecionadas no mapa.");
        }
        msg.append("\n\nNada será alterado agora: os objetos serão baixados, selecionados no mapa e mostrados numa janela de "
                + "revisão, onde você confere as etiquetas, edita se quiser e só então aplica.");
        if (todo.size() > CONFIRM_DOWNLOAD_ABOVE) {
            msg.append("\n\nSão muitos objetos: pode demorar e deixar o JOSM pesado.");
        }
        if (JOptionPane.showConfirmDialog(this, msg.toString(), TITLE, JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.QUESTION_MESSAGE) != JOptionPane.OK_OPTION) {
            return;
        }
        status.setText("Baixando " + todo.size() + " objeto(s) para revisão…");
        downloadThen(source, () -> showReview(todo, source));
    }

    /** Seleciona os objetos no mapa e abre a janela de revisão; só aplica o que o mapeador marcar. */
    /** Reclassifica o objeto com as tags atuais do JOSM e devolve o problema do mesmo tipo da linha (ou null). */
    private static AddrVerdict fresh(OsmPrimitive p, OverpassSearch.Row r) {
        Map<String, String> tags = new HashMap<>();
        for (String k : AddrRules.TAGS) {
            String v = p.get(k);
            if (v != null && !v.isEmpty()) {
                tags.put(k, v);
            }
        }
        List<AddrVerdict> now = r.verdict.kind == AddrKind.NO_STREET
                ? Collections.singletonList(AddrRules.noStreet(tags)) : AddrRules.classifyAll(tags);
        for (AddrVerdict v : now) {
            if (v != null && v.kind == r.verdict.kind && v.hasFix() && !v.sourceKey.isEmpty()
                    && v.sourceKey.equals(r.verdict.sourceKey)) {
                return v;
            }
        }
        return null;
    }

    private void showReview(List<OverpassSearch.Row> todo, List<OverpassSearch.Row> allRows) {
        DataSet ds = MainApplication.getLayerManager().getEditDataSet();
        if (ds == null) {
            status.setText("Nenhuma camada de dados ativa após o download.");
            return;
        }
        List<ReviewDialog.Item> items = new ArrayList<>();
        List<OsmPrimitive> prims = new ArrayList<>();
        int missing = 0;
        int changed = 0;
        for (OverpassSearch.Row r : todo) {
            OsmPrimitive p = ds.getPrimitiveById(r.id, typeOf(r));
            if (p == null || p.isDeleted() || p.isIncomplete()) {
                missing++;
            } else if (fresh(p, r) == null) {
                changed++; // o objeto no JOSM já não tem esse problema (ou foi alterado): não propõe
            } else {
                AddrVerdict v = fresh(p, r); // recalculado com as tags atuais do JOSM
                items.add(new ReviewDialog.Item(p, r.shortId(), v.sourceKey, v.current,
                        v.removeSource ? null : v.suggestion, v.extras(),
                        v.kind.getLabel() + (v.note == null ? "" : " – " + v.note), r));
                if (!prims.contains(p)) {
                    prims.add(p);
                }
            }
        }
        if (items.isEmpty()) {
            String m = "Nada a revisar: " + missing + " não baixado(s)/apagado(s), " + changed + " já corrigido(s) ou sem esse problema no JOSM.";
            status.setText(m);
            JOptionPane.showMessageDialog(this, m, TITLE, JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        for (OverpassSearch.Row r : allRows) { // também seleciona no mapa os objetos sem correção automática
            OsmPrimitive p = ds.getPrimitiveById(r.id, typeOf(r));
            if (p != null && !p.isDeleted() && !p.isIncomplete() && !prims.contains(p)) {
                prims.add(p);
            }
        }
        ds.setSelected(prims);
        AutoScaleAction.zoomTo(prims);
        status.setText(items.size() + " correção(ões) em revisão (nada foi alterado ainda)"
                + (changed > 0 ? "; " + changed + " já estavam diferentes e ficaram de fora" : "")
                + (missing > 0 ? "; " + missing + " não baixados/apagados" : "") + ".");
        new ReviewDialog(TITLE + " – Revisar correções", "Corrigir endereços/POIs", items, applied -> {
            for (ReviewDialog.Item it : applied) {
                OverpassSearch.Row r = (OverpassSearch.Row) it.ref;
                store.set(r.statusId(), r.verdict.kind, StatusStore.Status.FIXED);
            }
            try {
                store.save();
            } catch (IOException ex) {
                status.setText("Aplicadas, mas não foi possível salvar o status: " + ex.getMessage());
            }
            model.fireTableDataChanged();
            applyFilter();
            status.setText(applied.size() + " correção(ões) aplicada(s) no JOSM: confira as etiquetas e envie ao OSM.");
        }).setVisible(true);
    }

    // ------------------------------------------------------------------ CSV

    private void exportCsv() {
        List<OverpassSearch.Row> rows = visibleRows();
        if (rows.isEmpty()) {
            return;
        }
        JFileChooser fc = new JFileChooser();
        fc.setSelectedFile(new File("checkbusca-resultados.csv"));
        if (fc.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        Path path = fc.getSelectedFile().toPath();
        try (PrintWriter w = new PrintWriter(Files.newBufferedWriter(path, StandardCharsets.UTF_8))) {
            w.write('﻿');
            w.println("status;tipo;regiao;osm_tipo;osm_id;tag_origem;valor_atual;sugestao;observacao;lat;lon;url");
            for (OverpassSearch.Row r : rows) {
                w.println(String.join(";",
                        q(store.get(r.statusId(), r.verdict.kind).getLabel()), q(r.verdict.kind.getLabel()), q(r.uf),
                        q(r.type), Long.toString(r.id), q(r.verdict.sourceKey),
                        q(r.verdict.current), q(r.verdict.display()),
                        q(r.verdict.note == null ? "" : r.verdict.note),
                        String.format(Locale.ROOT, "%.6f", r.lat), String.format(Locale.ROOT, "%.6f", r.lon),
                        "https://www.openstreetmap.org/" + r.type + "/" + r.id));
            }
            status.setText(rows.size() + " linha(s) salvas em " + path + " (só as visíveis, conforme o filtro)");
        } catch (IOException ex) {
            JOptionPane.showMessageDialog(this, "Não foi possível salvar: " + ex.getMessage(), TITLE,
                    JOptionPane.ERROR_MESSAGE);
        }
    }

    private static String q(String s) {
        return '"' + s.replace("\"", "\"\"") + '"';
    }

    // ------------------------------------------------------------------ modelo da tabela

    private final class ResultsModel extends AbstractTableModel {
        private static final long serialVersionUID = 1L;
        private final transient List<OverpassSearch.Row> data = new ArrayList<>();

        void clear() {
            data.clear();
            fireTableDataChanged();
        }

        void addAll(List<OverpassSearch.Row> rows) {
            if (rows.isEmpty()) {
                return;
            }
            int first = data.size();
            data.addAll(rows);
            fireTableRowsInserted(first, data.size() - 1);
        }

        OverpassSearch.Row get(int row) {
            return data.get(row);
        }

        @Override
        public int getRowCount() {
            return data.size();
        }

        @Override
        public int getColumnCount() {
            return COLUMNS.length;
        }

        @Override
        public String getColumnName(int column) {
            return COLUMNS[column];
        }

        @Override
        public Object getValueAt(int row, int column) {
            OverpassSearch.Row r = data.get(row);
            switch (column) {
                case 0:
                    return store.get(r.statusId(), r.verdict.kind).getLabel();
                case 1:
                    return r.verdict.kind.getLabel();
                case 2:
                    return r.uf;
                case 3:
                    return r.shortId();
                case 4:
                    return r.verdict.sourceKey.isEmpty() ? "(nenhum)" : r.verdict.sourceKey + "=" + r.verdict.current;
                case 5:
                    return r.verdict.display();
                case 6:
                    return r.verdict.note == null ? "" : r.verdict.note;
                default:
                    return String.format(Locale.ROOT, "%.5f, %.5f", r.lat, r.lon);
            }
        }
    }
}
