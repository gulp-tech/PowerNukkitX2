package dev.kubix.regionguard.protection;

import dev.kubix.regionguard.core.RegionPolicy;
import org.powernukkitx.Player;
import org.powernukkitx.blockentity.BlockEntity;
import org.powernukkitx.blockentity.BlockEntityChest;
import org.powernukkitx.event.inventory.InventoryOpenEvent;
import org.powernukkitx.event.inventory.InventoryPickupItemEvent;
import org.powernukkitx.event.EventHandler;
import org.powernukkitx.event.EventPriority;
import org.powernukkitx.event.Listener;
import org.powernukkitx.event.block.BlockBreakEvent;
import org.powernukkitx.event.block.BlockPlaceEvent;
import org.powernukkitx.event.player.PlayerBucketEmptyEvent;
import org.powernukkitx.event.player.PlayerBucketFillEvent;
import org.powernukkitx.event.player.PlayerDropItemEvent;
import org.powernukkitx.event.player.PlayerInteractEvent;
import org.powernukkitx.level.Position;

/** Initial player-action protection. Other mechanics are not covered by this listener. */
public final class PlayerProtectionListener implements Listener {
    private final RegionPolicy policy;
    public PlayerProtectionListener(RegionPolicy policy) { this.policy = policy; }

    private boolean allowed(Player player, Position position, String flag) {
        if (player == null || position == null || position.getLevel() == null) return false;
        if (player.hasPermission("regionguard.bypass")) return true;
        return policy.canBuild(player.getUniqueId(), position.getLevel().getFolderName(),
                position.getFloorX(), position.getFloorY(), position.getFloorZ(), flag);
    }
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        if (!allowed(event.getPlayer(), event.getBlock(), "block-break")) event.setCancelled();
    }
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        if (!allowed(event.getPlayer(), event.getBlock(), "block-place")) event.setCancelled();
    }
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBucketFill(PlayerBucketFillEvent event) {
        if (!allowed(event.getPlayer(), event.getLiquid(), "block-break")) event.setCancelled();
    }
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBucketEmpty(PlayerBucketEmptyEvent event) {
        // In PNX 3.0.6 ordinary fluid buckets put the placement in blockClicked,
        // while some bucket implementations pass a different target as liquid.
        if (!allowed(event.getPlayer(), event.getBlockClicked(), "block-place")
                || !allowed(event.getPlayer(), event.getLiquid(), "block-place")) event.setCancelled();
    }
    private boolean allowedInteraction(Player player, Position position, String flag) {
        if (player == null || position == null || position.getLevel() == null) return false;
        if (player.hasPermission("regionguard.bypass")) return true;
        return policy.canInteract(player.getUniqueId(), position.getLevel().getFolderName(),
                position.getFloorX(), position.getFloorY(), position.getFloorZ(), flag);
    }
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent event) {
        // For air interactions PNX may synthesize an AIR block at 0,0,0: it is
        // not the clicked location and must not be treated as a world target.
        var action = event.getAction();
        if (action == PlayerInteractEvent.Action.LEFT_CLICK_AIR || action == PlayerInteractEvent.Action.RIGHT_CLICK_AIR) return;
        String flag = action == PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK || action == PlayerInteractEvent.Action.RIGHT_HOLD_BLOCK
                ? "use" : "interact";
        if (event.getBlock() != null && !allowedInteraction(event.getPlayer(), event.getBlock(), flag)) event.setCancelled();
    }
    /** item-pickup / item-drop: WorldGuard semantics — allow by default, deny only on explicit DENY. */
    private boolean flagAllows(Player player, Position position, String flag) {
        if (player == null || position == null || position.getLevel() == null) return false;
        if (player.hasPermission("regionguard.bypass")) return true;
        return policy.permitsFlag(position.getLevel().getFolderName(),
                position.getFloorX(), position.getFloorY(), position.getFloorZ(), flag, true);
    }
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPickup(InventoryPickupItemEvent event) {
        // Player inventories only; hopper pickup stays with HopperProtectionListener.
        if (event.getInventory() == null || !(event.getInventory().getHolder() instanceof Player player)) return;
        if (event.getItem() == null) return;
        if (!flagAllows(player, event.getItem(), "item-pickup")) event.setCancelled();
    }
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        Player player = event.getPlayer();
        if (player == null || player.getLevel() == null) return;
        if (!flagAllows(player, player, "item-drop")) event.setCancelled();
    }
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onInventoryOpen(InventoryOpenEvent event) {
        if (event.getInventory() == null || !(event.getInventory().getHolder() instanceof BlockEntity block)) return;
        Player player = event.getPlayer();
        if (!allowedInteraction(player, block, "chest-access")) { event.setCancelled(); return; }
        if (block instanceof BlockEntityChest chest && chest.isPaired()
                && (player == null || !player.hasPermission("regionguard.bypass"))) {
            BlockEntityChest other = chest.getPair();
            if (other == null || !allowedInteraction(player, other, "chest-access")) event.setCancelled();
        }
    }
}
