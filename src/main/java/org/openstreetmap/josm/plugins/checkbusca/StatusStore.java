// SPDX-License-Identifier: GPL-2.0-or-later
// Copyright (C) 2026 Raphael de Assis <raphael@umbraosm.com.br>
// Plugin checkBusca-Poi-Edi para o JOSM. Veja o arquivo LICENSE.
package org.openstreetmap.josm.plugins.checkbusca;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/** Guarda, por via e tipo de problema, se a ocorrência já foi corrigida ou deve ser ignorada. */
public final class StatusStore {

    public enum Status {
        PENDING("Pendente"),
        FIXED("Corrigida"),
        IGNORED("Ignorada");

        private final String label;

        Status(String label) {
            this.label = label;
        }

        public String getLabel() {
            return label;
        }
    }

    private final Properties props = new Properties();
    private final Path file;

    public StatusStore(Path file) {
        this.file = file;
    }

    /** Carrega o arquivo (se existir). Um arquivo ilegível é ignorado: começa vazio. */
    public static StatusStore load(Path file) {
        StatusStore s = new StatusStore(file);
        if (file != null && Files.isRegularFile(file)) {
            try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                s.props.load(r);
            } catch (IOException | IllegalArgumentException ex) {
                s.props.clear();
            }
        }
        return s;
    }

    private static String key(long wayId, AddrKind kind) {
        return wayId + ":" + kind.name();
    }

    public Status get(long wayId, AddrKind kind) {
        String v = props.getProperty(key(wayId, kind));
        if (v == null) {
            return Status.PENDING;
        }
        try {
            return Status.valueOf(v);
        } catch (IllegalArgumentException ex) {
            return Status.PENDING;
        }
    }

    public void set(long wayId, AddrKind kind, Status status) {
        if (status == Status.PENDING) {
            props.remove(key(wayId, kind));
        } else {
            props.setProperty(key(wayId, kind), status.name());
        }
    }

    public int size() {
        return props.size();
    }

    public void save() throws IOException {
        if (file == null) {
            return;
        }
        if (file.getParent() != null) {
            Files.createDirectories(file.getParent());
        }
        try (Writer w = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
            props.store(w, "CheckBusca - status das ocorrencias (id:TIPO=FIXED|IGNORED)");
        }
    }
}
