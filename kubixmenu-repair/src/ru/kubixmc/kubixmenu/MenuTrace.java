package ru.kubixmc.kubixmenu;

import java.util.Map;
import java.util.WeakHashMap;
import org.cloudburstmc.protocol.bedrock.packet.ContainerClosePacket;
import org.powernukkitx.Player;
import org.powernukkitx.event.server.PacketReceiveEvent;
import org.powernukkitx.inventory.Inventory;
import org.powernukkitx.plugin.PluginBase;

/** Temporary diagnostics for the experimental build; no item or chat content is logged. */
final class MenuTrace {
    private static final Map<Player, Long> RECENT = new WeakHashMap<>();
    static void install(PluginBase plugin) {
        plugin.getServer().getPluginManager().registerEvents(new MenuPacketTrace(), plugin);
    }
    static synchronized boolean recent(Player player) {
        Long last = RECENT.get(player);
        return last != null && System.nanoTime() - last < 10_000_000_000L;
    }
    static void window(Player player, String stage) {
        if (player == null) return;
        synchronized (MenuTrace.class) { RECENT.put(player, System.nanoTime()); }
        Inventory top = player.getTopWindow().orElse(null);
        int id = top == null ? -1 : player.getWindowId(top);
        player.getServer().getLogger().info("[KubixMENU trace] " + stage + " player=" + player.getName()
                + " top=" + (top == null ? "none" : top.getClass().getSimpleName()) + " id=" + id);
    }
    static void received(PacketReceiveEvent event) {
        if (!(event.getPacket() instanceof ContainerClosePacket packet)) return;
        Player player = event.getPlayer();
        if (player == null || !(player.getTopWindow().orElse(null) instanceof KubixMenuInventory)) return;
        Inventory referenced = player.getWindowById(packet.getContainerID());
        window(player, "client close t=" + System.currentTimeMillis() + " id=" + packet.getContainerID() + " type=" + packet.getContainerType()
                + " inventoryOpen=" + player.isInventoryOpen() + " inventoryId=" + player.getInventoryWindowId()
                + " referenced=" + (referenced == null ? "none" : referenced.getClass().getSimpleName()));
        // Never suppress -1: the real client also sends it when it rejects our window.
        // Keeping that window open indefinitely leaves a ghost fake block.
    }
}
