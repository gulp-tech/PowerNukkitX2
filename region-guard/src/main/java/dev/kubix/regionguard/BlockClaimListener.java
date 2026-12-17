package dev.kubix.regionguard;

import dev.kubix.regionguard.core.BlockClaim;
import dev.kubix.regionguard.core.Region;
import dev.kubix.regionguard.core.RegionManager;
import org.powernukkitx.block.Block;
import org.powernukkitx.event.EventHandler;
import org.powernukkitx.event.EventPriority;
import org.powernukkitx.event.Listener;
import org.powernukkitx.event.block.BlockBreakEvent;
import org.powernukkitx.event.block.BlockPlaceEvent;
import org.powernukkitx.level.Level;

import java.util.UUID;

/** Creates claims on placement and removes them after an owner's successful break. */
final class BlockClaimListener implements Listener {
    private final RegionGuardPlugin plugin;
    private final RegionManager regions;
    private final BlockClaimSettings settings;

    BlockClaimListener(RegionGuardPlugin plugin, RegionManager regions, BlockClaimSettings settings) {
        this.plugin = plugin;
        this.regions = regions;
        this.settings = settings;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        Block block = e.getBlock();
        BlockClaimSettings.Type type = settings.byBlock.get(block.getId());
        if (!settings.enabled || type == null) return;
        if (block.getLevel() == null || e.getPlayer() == null || e.getBlockReplace().getId().equals(block.getId())) {
            e.setCancelled(); return;
        }
        Level level = block.getLevel();
        BlockClaim claim = new BlockClaim(level.getFolderName(), "blockclaim_" + UUID.randomUUID().toString().replace("-", ""),
                block.getFloorX(), block.getFloorY(), block.getFloorZ(), type.radius(), e.getPlayer().getUniqueId(),
                type.name(), type.durability(), type.durability(), 0);
        try {
            Region proposed = claim.toRegion(level.getMinHeight(), level.getMaxHeight());
            if (!regions.putIfVacant(proposed)) {
                e.setCancelled();
                e.getPlayer().sendMessage("§cЗдесь приват пересекается с существующим регионом.");
                return;
            }
            // Event cancellation or failed placement must not leave a phantom claim.
            plugin.getServer().getScheduler().scheduleDelayedTask(plugin, () -> {
                try {
                    if (e.isCancelled() || !level.getBlock(claim.x(), claim.y(), claim.z()).getId().equals(type.block())) {
                        regions.removeBlockClaim(claim.world(), claim.id(), claim.owner());
                    } else if (e.getPlayer().isOnline()) {
                        e.getPlayer().sendMessage("§aПриват создан §7· §f" + claim.radius() + " §7блоков в каждую сторону");
                    }
                } catch (RuntimeException ex) { plugin.getLogger().error("Could not reconcile placed claim", ex); }
            }, 1);
        } catch (RuntimeException ex) {
            e.setCancelled();
            try { regions.removeBlockClaim(claim.world(), claim.id(), claim.owner()); }
            catch (RuntimeException rollback) { ex.addSuppressed(rollback); }
            plugin.getLogger().error("Could not create block claim", ex);
            e.getPlayer().sendMessage("§cНе удалось создать приват. Обратитесь к администрации.");
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        Block block = e.getBlock();
        if (block.getLevel() == null) return;
        for (Region region : regions.at(block.getLevel().getFolderName(), block.getFloorX(), block.getFloorY(), block.getFloorZ())) {
            if (!region.textFlags().containsKey("blockclaim.version")) continue;
            BlockClaim claim;
            try { claim = BlockClaim.fromRegion(region); }
            catch (IllegalArgumentException ex) { e.setCancelled(); return; }
            if (claim.x() != block.getFloorX() || claim.y() != block.getFloorY() || claim.z() != block.getFloorZ()) continue;
            if (e.getPlayer() == null || !claim.owner().equals(e.getPlayer().getUniqueId())) {
                e.setCancelled();
                if (e.getPlayer() != null) e.getPlayer().sendMessage("§cТолько владелец может убрать блок привата.");
                return;
            }
            Level level = block.getLevel();
            String original = block.getId();
            plugin.getServer().getScheduler().scheduleDelayedTask(plugin, () -> {
                try {
                    if (!e.isCancelled() && !level.getBlock(claim.x(), claim.y(), claim.z()).getId().equals(original)
                            && regions.removeBlockClaim(claim.world(), claim.id(), claim.owner()) && e.getPlayer().isOnline())
                        e.getPlayer().sendMessage("§7Приват удалён.");
                } catch (RuntimeException ex) { plugin.getLogger().error("Could not remove block claim", ex); }
            }, 1);
        }
    }
}
