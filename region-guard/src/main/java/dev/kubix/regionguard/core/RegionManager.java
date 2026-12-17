package dev.kubix.regionguard.core;

import java.util.List;
import java.util.Optional;

/** Returned regions and lists are immutable snapshots. Implementations must support concurrent reads and writes. */
public interface RegionManager {
    void put(Region region);
    /** Atomically creates a region only if its id is unused and its inclusive bounds
     * do not intersect any existing region in the same world. */
    default boolean putIfVacant(Region region) {
        throw new UnsupportedOperationException("Atomic vacant region creation is not supported");
    }
    /** Atomically applies a hit to a claim, preserving region membership and flags. */
    default BlockClaim.Hit hitBlockClaim(String world, String id, long nowMillis, long recoveryIntervalMillis) {
        throw new UnsupportedOperationException("Block claim mutations are not supported");
    }
    /** Atomically removes a claim only for its owner. */
    default boolean removeBlockClaim(String world, String id, java.util.UUID owner) {
        throw new UnsupportedOperationException("Block claim mutations are not supported");
    }
    boolean remove(String world, String id);
    Optional<Region> get(String world, String id);
    /** Obtain a stable snapshot before passing it to an async writer. */
    List<Region> snapshot();
    List<Region> at(String world, int x, int y, int z);
    /** Empty means no explicit value exists; caller determines the default. */
    Optional<FlagValue> resolveFlag(String world, int x, int y, int z, String flag);
}
