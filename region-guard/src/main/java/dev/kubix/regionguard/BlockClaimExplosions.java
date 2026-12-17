package dev.kubix.regionguard;

import dev.kubix.regionguard.core.BlockClaim;
import dev.kubix.regionguard.core.Region;
import dev.kubix.regionguard.core.RegionManager;
import org.powernukkitx.block.Block;
import org.powernukkitx.block.BlockID;
import org.powernukkitx.event.EventHandler;
import org.powernukkitx.event.EventPriority;
import org.powernukkitx.event.Listener;
import org.powernukkitx.event.block.BlockExplodeEvent;
import org.powernukkitx.event.entity.EntityExplodeEvent;
import org.powernukkitx.level.Position;
import org.powernukkitx.math.Vector3;

/** Blast proximity and line of sight, because resistant blocks are absent from PNX's affected-block list. */
final class BlockClaimExplosions implements Listener {
    private final RegionGuardPlugin plugin;
    private final RegionManager regions;
    private final BlockClaimSettings settings;
    BlockClaimExplosions(RegionGuardPlugin plugin, RegionManager regions, BlockClaimSettings settings) {
        this.plugin = plugin; this.regions = regions; this.settings = settings;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntityExplosion(EntityExplodeEvent e) { process(e.getPosition()); }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockExplosion(BlockExplodeEvent e) { process(e.getPosition()); }

    private void process(Position source) {
        if (source == null || source.getLevel() == null) return;
        var level = source.getLevel();
        if (!level.getServer().getSettings().gameplaySettings().enableExplosionBlockDamage()) return;
        String layer0 = level.getBlock(source.getFloorX(), source.getFloorY(), source.getFloorZ(), 0).getId();
        String layer1 = level.getBlock(source.getFloorX(), source.getFloorY(), source.getFloorZ(), 1).getId();
        if (layer0.equals(BlockID.WATER) || layer0.equals(BlockID.FLOWING_WATER)
                || layer1.equals(BlockID.WATER) || layer1.equals(BlockID.FLOWING_WATER)) return;
        for (Region region : regions.snapshot()) {
            if (!region.world().equals(level.getFolderName()) || !region.textFlags().containsKey("blockclaim.version")) continue;
            try {
                BlockClaim claim = BlockClaim.fromRegion(region);
                double dx = claim.x() + .5 - source.x, dy = claim.y() + .5 - source.y, dz = claim.z() + .5 - source.z;
                if (dx*dx + dy*dy + dz*dz > (double) settings.blastDistance * settings.blastDistance) continue;
                // An administrator may have subsequently added an overlapping
                // protected region. Its protection always takes precedence.
                if (regions.at(claim.world(), claim.x(), claim.y(), claim.z()).stream()
                        .anyMatch(other -> !other.id().equals(claim.id()))) continue;
                BlockClaimSettings.Type type = settings.byBlock.values().stream()
                        .filter(t -> t.name().equals(claim.type())).findFirst().orElse(null);
                if (type == null || !level.getBlock(claim.x(), claim.y(), claim.z()).getId().equals(type.block())) continue;
                var ray = level.raycastBlocks(new Vector3(source.x, source.y, source.z),
                        new Vector3(claim.x() + .5, claim.y() + .5, claim.z() + .5), true, false, .2, false, false, false);
                boolean reached = false, blocked = false;
                for (Block b : ray) {
                    if (b.getFloorX() == claim.x() && b.getFloorY() == claim.y() && b.getFloorZ() == claim.z()) { reached = true; break; }
                    if (b.isSolid()) { blocked = true; break; }
                }
                if (!reached || blocked) continue;
                BlockClaim.Hit hit = regions.hitBlockClaim(claim.world(), claim.id(), System.currentTimeMillis(), settings.recoveryMillis);
                if (hit.destroyed()) {
                    plugin.getServer().getScheduler().scheduleDelayedTask(plugin, () -> {
                        try {
                            // Never remove the protected region if the physical block
                            // could not be removed or another region now overlaps it.
                            if (regions.at(claim.world(), claim.x(), claim.y(), claim.z()).stream()
                                    .anyMatch(other -> !other.id().equals(claim.id()))) return;
                            Block current = level.getBlock(claim.x(), claim.y(), claim.z());
                            if (!current.getId().equals(type.block())) return;
                            if (level.setBlock(current, Block.get(BlockID.AIR), true, true))
                                regions.removeBlockClaim(claim.world(), claim.id(), claim.owner());
                        } catch (RuntimeException ex) { plugin.getLogger().error("Could not destroy block claim", ex); }
                    }, 1);
                }
            } catch (RuntimeException ex) { plugin.getLogger().error("Could not process claim explosion", ex); }
        }
    }
}
