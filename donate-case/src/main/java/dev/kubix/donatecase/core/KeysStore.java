package dev.kubix.donatecase.core;

import org.yaml.snakeyaml.Yaml;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Virtual case keys per player, stored in {@code plugins/DonateCase/keys.yml}:
 * {@code <player>: {<case>: <count>}}. Player names are keyed lowercase.
 * Pure data — no PNX classes, so tests run headless.
 */
public final class KeysStore {
    private final Path file;
    private final Map<String, Map<String, Integer>> byPlayer = new LinkedHashMap<>();

    public KeysStore(Path file) {
        this.file = file;
    }

    public synchronized void load() throws IOException {
        byPlayer.clear();
        if (!Files.exists(file)) return;
        try (InputStream in = Files.newInputStream(file)) {
            Object loaded = new Yaml().load(in);
            if (!(loaded instanceof Map<?, ?> top)) return;
            for (var entry : top.entrySet()) {
                if (!(entry.getKey() instanceof String player) || !(entry.getValue() instanceof Map<?, ?> cases)) continue;
                Map<String, Integer> counts = new LinkedHashMap<>();
                for (var ce : cases.entrySet()) {
                    if (ce.getKey() instanceof String caseId && ce.getValue() instanceof Number n) {
                        counts.put(caseId, Math.max(0, n.intValue()));
                    }
                }
                byPlayer.put(player.toLowerCase(Locale.ROOT), counts);
            }
        }
    }

    public synchronized void save() throws IOException {
        if (file.getParent() != null) Files.createDirectories(file.getParent());
        try (var writer = new OutputStreamWriter(Files.newOutputStream(file), StandardCharsets.UTF_8)) {
            new Yaml().dump(byPlayer, writer);
        }
    }

    public synchronized int get(String player, String caseId) {
        Map<String, Integer> counts = byPlayer.get(player.toLowerCase(Locale.ROOT));
        if (counts == null) return 0;
        return counts.getOrDefault(caseId, 0);
    }

    public synchronized void add(String player, String caseId, int delta) {
        Map<String, Integer> counts = byPlayer.computeIfAbsent(player.toLowerCase(Locale.ROOT), k -> new LinkedHashMap<>());
        int next = Math.max(0, counts.getOrDefault(caseId, 0) + delta);
        if (next == 0) counts.remove(caseId); else counts.put(caseId, next);
        if (counts.isEmpty()) byPlayer.remove(player.toLowerCase(Locale.ROOT));
    }

    /** Removes {@code amount} keys; returns false (and changes nothing) if not enough. */
    public synchronized boolean take(String player, String caseId, int amount) {
        if (get(player, caseId) < amount) return false;
        add(player, caseId, -amount);
        return true;
    }

    public synchronized Map<String, Integer> all(String player) {
        Map<String, Integer> counts = byPlayer.get(player.toLowerCase(Locale.ROOT));
        return counts == null ? Map.of() : Map.copyOf(counts);
    }
}
