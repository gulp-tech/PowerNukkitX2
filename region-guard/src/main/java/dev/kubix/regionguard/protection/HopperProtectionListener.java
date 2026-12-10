package dev.kubix.regionguard.protection;

import dev.kubix.regionguard.core.RegionManager;
import org.powernukkitx.block.BlockHopper;
import org.powernukkitx.blockentity.BlockEntityChest;
import org.powernukkitx.event.EventHandler;
import org.powernukkitx.event.EventPriority;
import org.powernukkitx.event.Listener;
import org.powernukkitx.event.block.ComposterEmptyEvent;
import org.powernukkitx.event.inventory.InventoryMoveItemEvent;
import org.powernukkitx.event.inventory.InventoryPickupItemEvent;
import org.powernukkitx.inventory.Inventory;
import org.powernukkitx.inventory.InventoryHolder;
import org.powernukkitx.level.Position;

/** Partial, conservative protection of event-emitting hopper paths, not all automation. */
public final class HopperProtectionListener implements Listener {
    private final RegionManager regions;

    public HopperProtectionListener(RegionManager regions) { this.regions = regions; }

    private boolean protectedAt(Position position) {
        return position == null || position.getLevel() == null || !regions.at(
                position.getLevel().getFolderName(), position.getFloorX(), position.getFloorY(), position.getFloorZ()).isEmpty();
    }

    private boolean protectedHolder(InventoryHolder holder) {
        if (holder == null || holder.getLevel() == null) return true;
        if (protectedAt(new Position(holder.getX(), holder.getY(), holder.getZ(), holder.getLevel()))) return true;
        // DoubleChestInventory.getHolder() exposes only the left side. Check both,
        // and fail closed when a declared pair is not currently accessible.
        if (holder instanceof BlockEntityChest chest && chest.isPaired()) {
            BlockEntityChest pair = chest.getPair();
            return pair == null || protectedAt(pair);
        }
        return false;
    }

    private boolean protectedInventory(Inventory inventory) {
        return inventory == null || protectedHolder(inventory.getHolder());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onMove(InventoryMoveItemEvent event) {
        // Restrict to PNX hopper sources; unknown inventories are denied on these
        // paths rather than attributing a virtual holder to an arbitrary region.
        if (!(event.getSource() instanceof BlockHopper.IHopper)) return;
        if (protectedHolder(event.getSource()) || protectedInventory(event.getInventory())
                || protectedInventory(event.getTargetInventory())) event.setCancelled();
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPickup(InventoryPickupItemEvent event) {
        Inventory inventory = event.getInventory();
        if (inventory == null || !(inventory.getHolder() instanceof BlockHopper.IHopper)) return;
        if (protectedInventory(inventory) || protectedAt(event.getItem())) event.setCancelled();
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onComposterEmpty(ComposterEmptyEvent event) {
        // PNX hopper extraction passes no player; player interaction is handled elsewhere.
        if (event.getPlayer() == null && protectedAt(event.getBlock())) event.setCancelled();
    }
}
