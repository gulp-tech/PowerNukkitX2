package dev.kubix.regionguard.core;

import java.util.List;
import java.util.UUID;

/** Conservative default protection for a known player. Bypass is a separate caller decision. */
public final class RegionPolicy {
    private final RegionManager manager;
    public RegionPolicy(RegionManager manager) { this.manager = manager; }

    /** Explicit action flag overrides build; absent flags require membership in every overlapping region. */
    public boolean canBuild(UUID player, String world, int x, int y, int z, String actionFlag) {
        return canAct(player, world, x, y, z, actionFlag, "build");
    }
    /** A specific interaction flag takes precedence over interact, then build, then membership. */
    public boolean canInteract(UUID player, String world, int x, int y, int z, String actionFlag) {
        return canAct(player, world, x, y, z, actionFlag, "interact", "build");
    }
    private boolean canAct(UUID player, String world, int x, int y, int z, String... flags) {
        if (player == null) return false;
        synchronized (manager) {
            List<Region> regions = manager.at(world, x, y, z);
            if (regions.isEmpty()) return true;
            for (String flag : flags) {
                var value = manager.resolveFlag(world, x, y, z, flag);
                if (value.isPresent()) return value.get() == FlagValue.ALLOW;
            }
            for (Region region : regions) if (!memberOf(region, player)) return false;
            return true;
        }
    }
    /** A region inherits owners/members from its parent. */
    private boolean memberOf(Region region, UUID player) {
        while (region != null) {
            if (region.owners().contains(player) || region.members().contains(player)) return true;
            region = region.parent() == null ? null : manager.get(region.world(), region.parent()).orElse(null);
        }
        return false;
    }
    public boolean permitsFlag(String world, int x, int y, int z, String flag, boolean defaultValue) {
        return manager.resolveFlag(world,x,y,z,flag).map(value -> value == FlagValue.ALLOW).orElse(defaultValue);
    }
}
