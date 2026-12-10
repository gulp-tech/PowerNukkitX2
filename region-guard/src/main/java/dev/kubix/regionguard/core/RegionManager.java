package dev.kubix.regionguard.core;

import java.util.List;
import java.util.Optional;

/** Returned regions and lists are immutable snapshots. Implementations must support concurrent reads and writes. */
public interface RegionManager {
    void put(Region region);
    boolean remove(String world, String id);
    Optional<Region> get(String world, String id);
    /** Obtain a stable snapshot before passing it to an async writer. */
    List<Region> snapshot();
    List<Region> at(String world, int x, int y, int z);
    /** Empty means no explicit value exists; caller determines the default. */
    Optional<FlagValue> resolveFlag(String world, int x, int y, int z, String flag);
}
