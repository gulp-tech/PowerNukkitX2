package dev.kubix.regionguard.core;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/** Thread-safe chunk indexed store; oversized regions use a bounded-memory fallback list. */
public final class ChunkRegionManager implements RegionManager {
    private static final long MAX_INDEXED_CHUNKS = 65_536;
    private static final Comparator<Region> ORDER = Comparator.comparingInt(Region::priority).reversed().thenComparing(Region::id);
    private record Key(String world, String id) {}
    private record ChunkKey(String world, int x, int z) {}
    private final Map<Key, Region> regions = new HashMap<>();
    private final Map<ChunkKey, Set<Key>> chunks = new HashMap<>();
    private final Map<String, Set<Key>> oversized = new HashMap<>();

    @Override public synchronized void put(Region region) {
        Objects.requireNonNull(region, "region");
        Key key = new Key(region.world(), region.id());
        validateParent(key, region.parent());
        Region old = regions.get(key);
        if (old != null) unindex(key, old);
        regions.put(key, region);
        index(key, region);
    }

    private void validateParent(Key key, String parent) {
        Set<String> visited = new HashSet<>();
        visited.add(key.id());
        while (parent != null) {
            if (!visited.add(parent)) throw new IllegalArgumentException("region parent cycle");
            Region ancestor = regions.get(new Key(key.world(), parent));
            if (ancestor == null) throw new IllegalArgumentException("parent does not exist in world: " + parent);
            parent = ancestor.parent();
        }
    }

    @Override public synchronized boolean remove(String world, String id) {
        Key key = new Key(world, id);
        Region old = regions.get(key);
        if (old == null) return false;
        if (regions.values().stream().anyMatch(r -> r.world().equals(world) && id.equals(r.parent())))
            throw new IllegalStateException("region has children");
        regions.remove(key);
        unindex(key, old);
        return true;
    }

    @Override public synchronized Optional<Region> get(String world, String id) {
        return Optional.ofNullable(regions.get(new Key(world, id)));
    }

    @Override public synchronized List<Region> snapshot() {
        return regions.values().stream()
                .sorted(Comparator.comparing(Region::world).thenComparing(Region::id))
                .toList();
    }

    @Override public synchronized List<Region> at(String world, int x, int y, int z) {
        Objects.requireNonNull(world, "world");
        Set<Key> candidates = new HashSet<>(chunks.getOrDefault(new ChunkKey(world, x >> 4, z >> 4), Set.of()));
        candidates.addAll(oversized.getOrDefault(world, Set.of()));
        List<Region> result = new ArrayList<>();
        for (Key key : candidates) {
            Region r = regions.get(key);
            if (r != null && r.contains(x, y, z)) result.add(r);
        }
        result.sort(ORDER);
        return List.copyOf(result);
    }

    @Override public synchronized Optional<FlagValue> resolveFlag(String world, int x, int y, int z, String flag) {
        Objects.requireNonNull(flag, "flag");
        Integer priority = null;
        FlagValue answer = null;
        for (Region region : at(world, x, y, z)) {
            if (priority != null && region.priority() < priority) break;
            FlagValue value = inheritedFlag(region, flag);
            if (value != null) {
                priority = region.priority();
                if (value == FlagValue.DENY) return Optional.of(FlagValue.DENY);
                answer = value;
            }
        }
        return Optional.ofNullable(answer);
    }

    private FlagValue inheritedFlag(Region region, String flag) {
        while (region != null) {
            FlagValue value = region.flags().get(flag);
            if (value != null) return value;
            region = region.parent() == null ? null : regions.get(new Key(region.world(), region.parent()));
        }
        return null;
    }

    private static long chunkCount(Region r) {
        long width = (long)(r.maxX() >> 4) - (r.minX() >> 4) + 1;
        long depth = (long)(r.maxZ() >> 4) - (r.minZ() >> 4) + 1;
        return width > MAX_INDEXED_CHUNKS / depth ? MAX_INDEXED_CHUNKS + 1 : width * depth;
    }

    private void index(Key key, Region r) {
        if (chunkCount(r) > MAX_INDEXED_CHUNKS) {
            oversized.computeIfAbsent(r.world(), ignored -> new HashSet<>()).add(key);
            return;
        }
        for (int x = r.minX() >> 4; x <= r.maxX() >> 4; x++)
            for (int z = r.minZ() >> 4; z <= r.maxZ() >> 4; z++)
                chunks.computeIfAbsent(new ChunkKey(r.world(), x, z), ignored -> new HashSet<>()).add(key);
    }

    private void unindex(Key key, Region r) {
        if (chunkCount(r) > MAX_INDEXED_CHUNKS) {
            removeKey(oversized, r.world(), key);
            return;
        }
        for (int x = r.minX() >> 4; x <= r.maxX() >> 4; x++)
            for (int z = r.minZ() >> 4; z <= r.maxZ() >> 4; z++)
                removeKey(chunks, new ChunkKey(r.world(), x, z), key);
    }

    private static <K> void removeKey(Map<K, Set<Key>> index, K indexKey, Key regionKey) {
        Set<Key> entries = index.get(indexKey);
        if (entries != null) {
            entries.remove(regionKey);
            if (entries.isEmpty()) index.remove(indexKey);
        }
    }
}
