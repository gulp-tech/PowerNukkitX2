package dev.kubix.regionguard.core;

import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/** Immutable region snapshot. All bounds are inclusive. */
public record Region(String world, String id, int minX, int minY, int minZ,
                     int maxX, int maxY, int maxZ, int priority, String parent,
                     Set<UUID> owners, Set<UUID> members, Map<String, FlagValue> flags,
                     Map<String, String> textFlags) {
    public Region {
        Objects.requireNonNull(world, "world");
        Objects.requireNonNull(id, "id");
        if (world.isBlank() || id.isBlank()) throw new IllegalArgumentException("world and id must not be blank");
        if (minX > maxX || minY > maxY || minZ > maxZ) throw new IllegalArgumentException("invalid bounds");
        owners = Set.copyOf(owners); members = Set.copyOf(members);
        flags = Map.copyOf(flags); textFlags = Map.copyOf(textFlags);
        if (flags.keySet().stream().anyMatch(String::isBlank) || textFlags.keySet().stream().anyMatch(String::isBlank))
            throw new IllegalArgumentException("empty flag");
    }
    public Region(String world, String id, int minX, int minY, int minZ, int maxX, int maxY, int maxZ,
                  int priority, String parent, Set<UUID> owners, Set<UUID> members, Map<String, FlagValue> flags) {
        this(world, id, minX, minY, minZ, maxX, maxY, maxZ, priority, parent, owners, members, flags, Map.of());
    }
    public static Region cuboid(String world, String id, int x1, int y1, int z1, int x2, int y2, int z2) {
        return new Region(world, id, Math.min(x1,x2), Math.min(y1,y2), Math.min(z1,z2),
                Math.max(x1,x2), Math.max(y1,y2), Math.max(z1,z2), 0, null, Set.of(), Set.of(), Map.of(), Map.of());
    }
    public boolean contains(int x, int y, int z) {
        return x >= minX && x <= maxX && y >= minY && y <= maxY && z >= minZ && z <= maxZ;
    }
    public Region copy(int minX, int minY, int minZ, int maxX, int maxY, int maxZ,
                       int priority, String parent, Set<UUID> owners, Set<UUID> members,
                       Map<String, FlagValue> flags, Map<String, String> textFlags) {
        return new Region(world, id, minX, minY, minZ, maxX, maxY, maxZ, priority, parent, owners, members, flags, textFlags);
    }
}
