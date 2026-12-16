package dev.kubix.donatecase.core;

import org.yaml.snakeyaml.Yaml;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Stores every case as its own YAML file in {@code plugins/DonateCase/cases/}.
 * Files appear only when an admin creates a case in game — the plugin ships
 * no prebuilt cases. Safe to call from the server thread only (v1).
 */
public final class CaseRepository {
    private final Path dir;
    private final Map<String, CaseData> byName = new LinkedHashMap<>();
    private final Map<String, CaseData> byPos = new LinkedHashMap<>();

    public CaseRepository(Path casesDir) {
        this.dir = casesDir;
    }

    public Path directory() {
        return dir;
    }

    /** (Re)reads every {@code *.yml} file; broken files are skipped and logged by the caller. */
    public synchronized LoadResult loadAll() throws IOException {
        Files.createDirectories(dir);
        byName.clear();
        byPos.clear();
        LoadResult result = new LoadResult();
        try (Stream<Path> files = Files.list(dir)) {
            for (Path file : files.filter(p -> p.getFileName().toString().endsWith(".yml")).sorted().toList()) {
                try (InputStream in = Files.newInputStream(file)) {
                    CaseData data = readYaml(in);
                    if (data == null || !CaseData.isValidName(data.name)) {
                        result.skipped.add(file.getFileName().toString());
                        continue;
                    }
                    index(data);
                    result.loaded++;
                } catch (RuntimeException broken) {
                    result.skipped.add(file.getFileName().toString());
                }
            }
        }
        return result;
    }

    public synchronized void save(CaseData data) throws IOException {
        Files.createDirectories(dir);
        Path file = dir.resolve(data.name + ".yml");
        try (Writer writer = new OutputStreamWriter(Files.newOutputStream(file), StandardCharsets.UTF_8)) {
            new Yaml().dump(toMap(data), writer);
        }
        // Reindex: position or rewards may have changed.
        byName.remove(data.name);
        for (String key : new ArrayList<>(byPos.keySet())) {
            if (byPos.get(key) == data || data.name.equals(byPos.get(key).name)) byPos.remove(key);
        }
        index(data);
    }

    public synchronized boolean delete(String name) throws IOException {
        CaseData existing = byName.get(name);
        if (existing == null) return false;
        Files.deleteIfExists(dir.resolve(name + ".yml"));
        byName.remove(name);
        byPos.remove(existing.positionKey());
        return true;
    }

    public synchronized CaseData byName(String name) {
        return byName.get(name);
    }

    public synchronized CaseData byPos(String world, int x, int y, int z) {
        return byPos.get(CaseData.positionKey(world, x, y, z));
    }

    public synchronized Collection<CaseData> all() {
        List<CaseData> sorted = new ArrayList<>(byName.values());
        sorted.sort(Comparator.comparing(c -> c.name));
        return sorted;
    }

    public synchronized int size() {
        return byName.size();
    }

    private void index(CaseData data) {
        byName.put(data.name, data);
        byPos.put(data.positionKey(), data);
    }

    static CaseData readYaml(InputStream in) {
        Object loaded = new Yaml().load(in);
        if (!(loaded instanceof Map<?, ?> map)) return null;
        Object name = map.get("name");
        Object world = map.get("world");
        if (!(name instanceof String) || !(world instanceof String)) return null;
        CaseData data = new CaseData((String) name, (String) world,
                asInt(map.get("x")), asInt(map.get("y")), asInt(map.get("z")));
        if (map.get("rewards") instanceof List<?> rewards) {
            for (Object entry : rewards) {
                if (!(entry instanceof Map<?, ?> rm)) continue;
                Object id = rm.get("id");
                Reward reward;
                if ("command".equals(rm.get("type"))) {
                    if (!(rm.get("command") instanceof String cmd) || cmd.isEmpty()) continue;
                    reward = Reward.command(cmd, asInt(rm.get("weight")));
                } else {
                    if (!(id instanceof String)) continue;
                    reward = new Reward((String) id, asInt(rm.get("meta")), asInt(rm.get("count")),
                            rm.get("name") instanceof String n ? n : "", asInt(rm.get("weight")));
                }
                if (rm.get("type") instanceof String t) reward.type = t;
                if (rm.get("name") instanceof String n && !n.isBlank()) reward.name = n;
                data.rewards.add(reward);
            }
        }
        if (map.get("display") instanceof String d && !d.isBlank()) data.display = d;
        if (map.get("animation") instanceof String a && !a.isBlank()) data.animation = a;
        if (map.get("hologram") instanceof String h) data.hologram = h;
        return data;
    }

    static Map<String, Object> toMap(CaseData data) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("name", data.name);
        map.put("world", data.world);
        map.put("x", data.x);
        map.put("y", data.y);
        map.put("z", data.z);
        List<Map<String, Object>> rewards = new ArrayList<>();
        for (Reward reward : data.rewards) {
            Map<String, Object> rm = new LinkedHashMap<>();
            rm.put("type", reward.type);
            if (reward.isCommand()) {
                rm.put("command", reward.command);
                if (reward.name != null && !reward.name.isEmpty()) rm.put("name", reward.name);
            } else {
                rm.put("id", reward.id);
                rm.put("meta", reward.meta);
                rm.put("count", reward.count);
                rm.put("name", reward.name == null ? "" : reward.name);
            }
            rm.put("weight", reward.weight);
            rewards.add(rm);
        }
        map.put("rewards", rewards);
        if (data.display != null) map.put("display", data.display);
        if (data.animation != null) map.put("animation", data.animation);
        if (data.hologram != null) map.put("hologram", data.hologram);
        return map;
    }

    private static int asInt(Object value) {
        return value instanceof Number n ? n.intValue() : 0;
    }

    /** Result of a full reload: how many files loaded, which were skipped. */
    public static final class LoadResult {
        public int loaded;
        public final List<String> skipped = new ArrayList<>();
    }
}
