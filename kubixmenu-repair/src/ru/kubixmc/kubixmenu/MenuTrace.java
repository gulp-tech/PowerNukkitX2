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
        window(player, "client close id=" + packet.getContainerID());
    }
}
