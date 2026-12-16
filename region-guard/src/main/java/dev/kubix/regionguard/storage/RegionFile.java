package dev.kubix.regionguard.storage;

import com.google.gson.*;
import dev.kubix.regionguard.core.*;
import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** Versioned, atomic region file. Callers must order writes and handle failures. */
public final class RegionFile {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private final Path file;
    public RegionFile(Path file) { this.file = file.toAbsolutePath(); }

    public synchronized void save(List<Region> regions) throws IOException {
        JsonObject root = new JsonObject(); root.addProperty("version", 1);
        JsonArray array = new JsonArray();
        for (Region r : regions) {
            JsonObject x = new JsonObject();
            x.addProperty("world", r.world()); x.addProperty("id", r.id());
            x.addProperty("minX", r.minX()); x.addProperty("minY", r.minY()); x.addProperty("minZ", r.minZ());
            x.addProperty("maxX", r.maxX()); x.addProperty("maxY", r.maxY()); x.addProperty("maxZ", r.maxZ());
            x.addProperty("priority", r.priority());
            if (r.parent() != null) x.addProperty("parent", r.parent());
            x.add("owners", uuids(r.owners())); x.add("members", uuids(r.members()));
            JsonObject flags = new JsonObject();
            r.flags().entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(e -> flags.addProperty(e.getKey(), e.getValue().name()));
            x.add("flags", flags);
            JsonObject textFlags = new JsonObject();
            r.textFlags().entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(e -> textFlags.addProperty(e.getKey(), e.getValue()));
            x.add("textFlags", textFlags); array.add(x);
        }
        root.add("regions", array);
        Path dir = file.getParent(); Files.createDirectories(dir);
        Path temp = Files.createTempFile(dir, ".regions-", ".tmp");
        try {
            Files.writeString(temp, GSON.toJson(root), StandardCharsets.UTF_8, StandardOpenOption.TRUNCATE_EXISTING);
            try (FileChannel channel = FileChannel.open(temp, StandardOpenOption.WRITE)) { channel.force(true); }
            Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally { Files.deleteIfExists(temp); }
    }
    private JsonArray uuids(Set<UUID> ids) {
        JsonArray array = new JsonArray(); ids.stream().map(UUID::toString).sorted().forEach(array::add); return array;
    }
    public synchronized List<Region> load() throws IOException {
        if (Files.notExists(file)) return List.of();
        try {
            JsonObject root = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
            if (integer(root, "version") != 1) throw new IllegalArgumentException("unsupported version");
            Map<Key, Region> regions = new LinkedHashMap<>();
            for (JsonElement element : root.getAsJsonArray("regions")) {
                JsonObject x = element.getAsJsonObject();
                var flags = new HashMap<String, FlagValue>();
                x.getAsJsonObject("flags").entrySet().forEach(e -> flags.put(e.getKey(), FlagValue.valueOf(e.getValue().getAsString())));
                var textFlags = new HashMap<String, String>();
                x.getAsJsonObject("textFlags").entrySet().forEach(e -> textFlags.put(e.getKey(), e.getValue().getAsString()));
                Region r = new Region(string(x,"world"), string(x,"id"), integer(x,"minX"), integer(x,"minY"), integer(x,"minZ"),
                        integer(x,"maxX"), integer(x,"maxY"), integer(x,"maxZ"), integer(x,"priority"),
                        x.has("parent") ? string(x,"parent") : null, uuidSet(x,"owners"), uuidSet(x,"members"), flags, textFlags);
                if (regions.putIfAbsent(new Key(r.world(), r.id()), r) != null) throw new IllegalArgumentException("duplicate region");
            }
            List<Region> sorted = new ArrayList<>(); Set<Key> done = new HashSet<>();
            for (Key key : regions.keySet()) {
                List<Key> chain = new ArrayList<>(); Set<Key> pending = new HashSet<>(); Key current = key;
                while (!done.contains(current)) {
                    if (!pending.add(current)) throw new IllegalArgumentException("parent cycle");
                    Region r = regions.get(current);
                    if (r == null) throw new IllegalArgumentException("missing parent");
                    chain.add(current);
                    if (r.parent() == null) break;
                    current = new Key(r.world(), r.parent());
                }
                for (int i=chain.size()-1; i>=0; i--) {
                    Key next = chain.get(i); if (done.add(next)) sorted.add(regions.get(next));
                }
            }
            return List.copyOf(sorted);
        } catch (RuntimeException e) { throw new IOException("Invalid region file " + file, e); }
    }
    private record Key(String world, String id) {}
    private static String string(JsonObject x, String key) {
        JsonElement e = x.get(key);
        if (e == null || !e.isJsonPrimitive() || !e.getAsJsonPrimitive().isString()) throw new IllegalArgumentException("invalid " + key);
        return e.getAsString();
    }
    private static int integer(JsonObject x, String key) {
        JsonElement e = x.get(key);
        if (e == null || !e.isJsonPrimitive() || !e.getAsJsonPrimitive().isNumber()) throw new IllegalArgumentException("invalid " + key);
        return new java.math.BigDecimal(e.getAsString()).intValueExact();
    }
    private static Set<UUID> uuidSet(JsonObject x, String key) {
        var result = new HashSet<UUID>();
        for (JsonElement e : x.getAsJsonArray(key)) {
            if (!e.isJsonPrimitive() || !e.getAsJsonPrimitive().isString()) throw new IllegalArgumentException("invalid UUID");
            if (!result.add(UUID.fromString(e.getAsString()))) throw new IllegalArgumentException("duplicate UUID");
        }
        return result;
    }
}
