package ru.kubixmc.kubixmenu;

import org.cloudburstmc.protocol.bedrock.packet.ContainerClosePacket;
import org.powernukkitx.Player;
import org.powernukkitx.event.server.PacketReceiveEvent;
import org.powernukkitx.inventory.Inventory;

/** Temporary, minimal diagnostics for the experimental build. No chat content is logged. */
final class MenuTrace {
    static void window(Player player, String stage) {
        if (player == null) return;
        Inventory top = player.getTopWindow().orElse(null);
        int id = top == null ? -1 : player.getWindowId(top);
        player.getServer().getLogger().info("[KubixMENU trace] " + stage + " player=" + player.getName()
                + " top=" + (top == null ? "none" : top.getClass().getSimpleName()) + " id=" + id);
    }
    static void received(PacketReceiveEvent event) {
        if (!(event.getPacket() instanceof ContainerClosePacket packet)) return;
        Player player = event.getPlayer();
        if (player == null || !(player.getTopWindow().orElse(null) instanceof KubixMenuInventory)) return;
        Inventory top = player.getTopWindow().orElse(null);
        Inventory referenced = player.getWindowById(packet.getContainerID());
        window(player, "client close id=" + packet.getContainerID() + " type=" + packet.getContainerType()
                + " inventoryOpen=" + player.isInventoryOpen() + " inventoryId=" + player.getInventoryWindowId()
                + " referenced=" + (referenced == null ? "none" : referenced.getClass().getSimpleName()));
        // PNX resetInventory closes the current top window even when -1 denotes its
        // permanent crafting window. Only intercept the safe, empty-grid case;
        // otherwise let PNX return cursor/crafting items normally.
        // In the real-client trace a failed double chest sends -1 immediately.
        // Let PNX close it rather than leave a ghost chest and a stuck top window.
        if (top instanceof DoubleChestMenuInventory) return;
        if (event.isCancelled() || packet.getContainerID() != -1 || player.getWindowId(top) < 0
                || player.isInventoryOpen() || player.getInventoryWindowId() == -1
                || !empty(player.getCraftingGrid()) || !empty(player.getCursorInventory())) return;
        ContainerClosePacket response = new ContainerClosePacket();
        response.setContainerID(packet.getContainerID());
        response.setContainerType(referenced == null ? packet.getContainerType() : referenced.getType());
        response.setServerInitiatedClose(false);
        event.setCancelled(true);
        player.sendPacket(response);
        player.setClosingWindowId(Integer.MIN_VALUE);
        window(player, "acknowledged close -1 without resetting menu");
    }
    private static boolean empty(Inventory inventory) {
        return inventory != null && inventory.getContents().values().stream().allMatch(item -> item == null || item.isNull());
    }
}
