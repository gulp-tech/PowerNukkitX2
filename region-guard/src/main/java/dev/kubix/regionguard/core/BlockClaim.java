package dev.kubix.regionguard.core;

import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/** Persistent state of a block claim, stored with its RegionGuard region.
 * This class has no event listeners and does not create claims by itself.
 */
public record BlockClaim(String world, String id, int x, int y, int z,
                         int radius, UUID owner, String type, int maxDurability,
                         int durability, long nextRecoveryMillis) {
    private static final String PREFIX = "blockclaim.";
    public BlockClaim {
        Objects.requireNonNull(world); Objects.requireNonNull(id); Objects.requireNonNull(owner);
        Objects.requireNonNull(type);
        if (world.isBlank() || id.isBlank() || type.isBlank()) throw new IllegalArgumentException("blank claim field");
        if (radius < 0 || radius > 10000) throw new IllegalArgumentException("invalid claim radius");
        if (maxDurability < 0 || durability < 0 || durability > maxDurability)
            throw new IllegalArgumentException("invalid durability");
        if (nextRecoveryMillis < 0 || (durability == maxDurability && nextRecoveryMillis != 0)
                || (durability < maxDurability && nextRecoveryMillis == 0))
            throw new IllegalArgumentException("invalid recovery time");
    }

    /** A radius of 5 means 5 blocks to each side (11 inclusive blocks). */
    public Region toRegion(int worldMinY, int worldMaxY) {
        if (worldMinY > worldMaxY || y < worldMinY || y > worldMaxY)
            throw new IllegalArgumentException("claim is outside world height");
        int minX = Math.subtractExact(x, radius), maxX = Math.addExact(x, radius);
        int minZ = Math.subtractExact(z, radius), maxZ = Math.addExact(z, radius);
        int minY = (int) Math.max((long) worldMinY, (long) y - radius);
        int maxY = (int) Math.min((long) worldMaxY, (long) y + radius);
        Map<String, String> metadata = Map.of(
                PREFIX + "version", "1", PREFIX + "type", type,
                PREFIX + "x", Integer.toString(x), PREFIX + "y", Integer.toString(y),
                PREFIX + "z", Integer.toString(z), PREFIX + "radius", Integer.toString(radius),
                PREFIX + "owner", owner.toString(), PREFIX + "max", Integer.toString(maxDurability),
                PREFIX + "current", Integer.toString(durability), PREFIX + "next", Long.toString(nextRecoveryMillis));
        return new Region(world, id, minX, minY, minZ, maxX, maxY, maxZ,
                0, null, Set.of(owner), Set.of(), Map.of(), metadata);
    }

    /** Parse only marked claims; malformed records are rejected, not treated as ordinary regions. */
    public static BlockClaim fromRegion(Region region) {
        Map<String, String> m = region.textFlags();
        if (!"1".equals(m.get(PREFIX + "version"))) throw new IllegalArgumentException("unknown claim version");
        try {
            return new BlockClaim(region.world(), region.id(),
                    Integer.parseInt(m.get(PREFIX + "x")), Integer.parseInt(m.get(PREFIX + "y")),
                    Integer.parseInt(m.get(PREFIX + "z")), Integer.parseInt(m.get(PREFIX + "radius")),
                    UUID.fromString(m.get(PREFIX + "owner")), m.get(PREFIX + "type"),
                    Integer.parseInt(m.get(PREFIX + "max")), Integer.parseInt(m.get(PREFIX + "current")),
                    Long.parseLong(m.get(PREFIX + "next")));
        } catch (RuntimeException ex) {
            throw new IllegalArgumentException("invalid claim metadata: " + region.id(), ex);
        }
    }

    /** Update durability without discarding member lists or administrator flags. */
    public Region updateRegion(Region region) {
        BlockClaim existing = fromRegion(region);
        if (!world.equals(existing.world) || !id.equals(existing.id) || x != existing.x || y != existing.y
                || z != existing.z || radius != existing.radius || !owner.equals(existing.owner)
                || !type.equals(existing.type) || maxDurability != existing.maxDurability)
            throw new IllegalArgumentException("claim identity does not match region");
        var metadata = new java.util.HashMap<>(region.textFlags());
        metadata.put(PREFIX + "current", Integer.toString(durability));
        metadata.put(PREFIX + "next", Long.toString(nextRecoveryMillis));
        return region.copy(region.minX(), region.minY(), region.minZ(), region.maxX(), region.maxY(), region.maxZ(),
                region.priority(), region.parent(), region.owners(), region.members(), region.flags(), metadata);
    }

    /** One hit consumes a point; at zero, the next hit destroys the block. */
    public Hit hit(long nowMillis, long recoveryIntervalMillis) {
        BlockClaim recovered = recover(nowMillis, recoveryIntervalMillis);
        if (recovered.durability == 0) return new Hit(recovered, true);
        long next = recovered.nextRecoveryMillis;
        if (recovered.durability == recovered.maxDurability)
            next = Math.addExact(nowMillis, recoveryIntervalMillis);
        return new Hit(new BlockClaim(world, id, x, y, z, radius, owner, type,
                maxDurability, recovered.durability - 1, next), false);
    }

    /** Recovers one point per interval, including time spent offline. */
    public BlockClaim recover(long nowMillis, long intervalMillis) {
        if (nowMillis < 0 || intervalMillis <= 0) throw new IllegalArgumentException("invalid clock or recovery interval");
        if (durability == maxDurability || nowMillis < nextRecoveryMillis) return this;
        long count = 1 + (nowMillis - nextRecoveryMillis) / intervalMillis;
        int missing = maxDurability - durability;
        if (count >= missing)
            return new BlockClaim(world, id, x, y, z, radius, owner, type, maxDurability, maxDurability, 0);
        long next = Math.addExact(nextRecoveryMillis, Math.multiplyExact(count, intervalMillis));
        return new BlockClaim(world, id, x, y, z, radius, owner, type, maxDurability,
                durability + (int) count, next);
    }
    public record Hit(BlockClaim claim, boolean destroyed) {}
}
