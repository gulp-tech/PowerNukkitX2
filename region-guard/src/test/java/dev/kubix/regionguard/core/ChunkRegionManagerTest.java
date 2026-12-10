package dev.kubix.regionguard.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/** Executable tests without server or third-party dependencies. */
public final class ChunkRegionManagerTest {
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
    private static Region region(String world, String id, int min, int max, int priority, String parent, Map<String, FlagValue> flags) {
        return new Region(world, id, min, -20, min, max, 20, max, priority, parent, Set.of(), Set.of(), flags);
    }
    private static void expectFailure(Class<? extends Throwable> type, Runnable action) {
        try { action.run(); } catch (Throwable e) {
            if (type.isInstance(e)) return;
            throw new AssertionError("wrong exception", e);
        }
        throw new AssertionError("expected " + type.getSimpleName());
    }
    private static void deterministicTests() {
        var store = new ChunkRegionManager();
        store.put(region("world", "base", -32, 31, 0, null, Map.of("build", FlagValue.DENY)));
        store.put(region("world", "child", -1, 1, 10, "base", Map.of()));
        store.put(region("other", "base", -1, 1, 100, null, Map.of("build", FlagValue.ALLOW)));
        check(store.at("world", -1, 0, -1).getFirst().id().equals("child"), "priority and negative chunks");
        check(store.resolveFlag("world", 0, 0, 0, "build").orElseThrow() == FlagValue.DENY, "inheritance");
        check(store.resolveFlag("other", 0, 0, 0, "build").orElseThrow() == FlagValue.ALLOW, "world isolation");
        check(store.resolveFlag("world", 0, 0, 0, "missing").isEmpty(), "unset");
        store.put(region("world", "child", -1, 1, 10, "base", Map.of("build", FlagValue.ALLOW)));
        check(store.resolveFlag("world", 0, 0, 0, "build").orElseThrow() == FlagValue.ALLOW, "override");
        store.put(region("world", "equal", -1, 1, 10, null, Map.of("build", FlagValue.DENY)));
        check(store.resolveFlag("world", 0, 0, 0, "build").orElseThrow() == FlagValue.DENY, "equal priority deny wins");
        expectFailure(IllegalArgumentException.class, () -> store.put(region("world", "base", -32, 31, 0, "child", Map.of())));
        expectFailure(IllegalArgumentException.class, () -> store.put(region("world", "x", 0, 1, 0, "nope", Map.of())));
        expectFailure(IllegalStateException.class, () -> store.remove("world", "base"));
        check(store.get("world", "base").orElseThrow().parent() == null, "failed update unchanged");
        List<Region> savedSnapshot = store.snapshot();
        store.put(region("world", "equal", 100, 101, 10, null, Map.of()));
        check(savedSnapshot.stream().filter(r -> r.id().equals("equal")).findFirst().orElseThrow().minX() == -1, "snapshot isolation");
        expectFailure(UnsupportedOperationException.class, () -> savedSnapshot.clear());
        check(store.at("world", 0, 0, 0).size() == 2, "reindex old position");
        check(store.at("world", 100, 0, 100).size() == 1, "reindex new position");
        check(store.remove("world", "equal"), "remove");
        check(store.at("world", 100, 0, 100).isEmpty(), "remove index");
        Region big = Region.cuboid("large", "huge", Integer.MIN_VALUE, -1, Integer.MIN_VALUE, Integer.MAX_VALUE, 1, Integer.MAX_VALUE);
        store.put(big);
        check(store.at("large", Integer.MIN_VALUE, 0, Integer.MAX_VALUE).equals(List.of(big)), "huge region overflow fallback");
        check(store.at("large", 0, 2, 0).isEmpty(), "height");
        check(store.remove("large", "huge"), "huge remove");
        check(store.at("large", 0, 0, 0).isEmpty(), "huge index removal");
        var owners = new java.util.HashSet<UUID>();
        var owner = UUID.randomUUID(); owners.add(owner);
        var flags = new java.util.HashMap<String, FlagValue>(); flags.put("pvp", FlagValue.DENY);
        Region snapshot = new Region("w", "s", 0,0,0, 0,0,0, 0,null,owners,Set.of(),flags);
        owners.clear(); flags.clear();
        check(snapshot.owners().contains(owner) && snapshot.flags().containsKey("pvp"), "defensive copies");
        expectFailure(UnsupportedOperationException.class, () -> snapshot.owners().clear());
        expectFailure(UnsupportedOperationException.class, () -> store.at("world", 0, 0, 0).clear());
    }
    private static void compareToBruteForce() {
        Random random = new Random(12345);
        var store = new ChunkRegionManager();
        List<Region> regions = new ArrayList<>();
        for (int i = 0; i < 500; i++) {
            int x = random.nextInt(1001) - 500, z = random.nextInt(1001) - 500;
            var r = new Region("w", "id" + i, x, -20, z, x + random.nextInt(100), 20,
                    z + random.nextInt(100), random.nextInt(10), null, Set.of(), Set.of(), Map.of());
            regions.add(r); store.put(r);
        }
        for (int i = 0; i < 3000; i++) {
            int x = random.nextInt(1201) - 600, z = random.nextInt(1201) - 600;
            var expected = regions.stream().filter(r -> r.contains(x, 0, z)).map(Region::id).collect(java.util.stream.Collectors.toSet());
            var actual = store.at("w", x, 0, z).stream().map(Region::id).collect(java.util.stream.Collectors.toSet());
            check(expected.equals(actual), "indexed lookup differs at " + x + "," + z);
        }
    }
    private static void concurrencyTest() throws Exception {
        var store = new ChunkRegionManager();
        store.put(region("w", "parent", -100, 100, 0, null, Map.of("build", FlagValue.DENY)));
        store.put(region("w", "child", -1, 1, 10, "parent", Map.of()));
        var executor = java.util.concurrent.Executors.newFixedThreadPool(4);
        try {
            var writer = executor.submit(() -> {
                for (int i = 0; i < 2000; i++)
                    store.put(region("w", "child", i % 2 == 0 ? -1 : 200, i % 2 == 0 ? 1 : 201, 10, "parent", Map.of()));
            });
            var readers = new ArrayList<java.util.concurrent.Future<?>>();
            for (int i = 0; i < 3; i++) readers.add(executor.submit(() -> {
                for (int j = 0; j < 2000; j++) {
                    check(store.resolveFlag("w", 0, 0, 0, "build").orElseThrow() == FlagValue.DENY, "concurrent flag");
                    check(!store.snapshot().isEmpty(), "concurrent snapshot");
                }
            }));
            writer.get();
            for (var reader : readers) reader.get();
        } finally { executor.shutdownNow(); }
    }
    public static void main(String[] args) throws Exception {
        deterministicTests(); compareToBruteForce(); concurrencyTest();
        System.out.println("ChunkRegionManager tests passed");
    }
}
