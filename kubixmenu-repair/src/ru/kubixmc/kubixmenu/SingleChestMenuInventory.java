package ru.kubixmc.kubixmenu;

import org.cloudburstmc.math.vector.Vector3i;
import org.cloudburstmc.protocol.bedrock.packet.ContainerOpenPacket;
import org.powernukkitx.Player;
import org.powernukkitx.inventory.fake.FakeInventory;
import org.powernukkitx.inventory.fake.FakeBlock;
import org.powernukkitx.inventory.fake.FakeInventoryType;
import org.powernukkitx.math.Vector3;
import org.powernukkitx.plugin.PluginBase;

/** A 27-slot chest fallback, avoiding the unreliable client-only entity path. */
final class SingleChestMenuInventory extends FakeInventory implements KubixMenuInventory {
    private final PluginBase plugin;
    private final FakeBlock chest;
    SingleChestMenuInventory(PluginBase plugin, String title, int size) {
        super(size == 54 ? FakeInventoryType.DOUBLE_CHEST : FakeInventoryType.CHEST, title);
        if (size != 27 && size != 54) throw new IllegalArgumentException("Unsupported size: " + size);
        this.chest = size == 54 ? new SafeDoubleChest("minecraft:chest", "Chest")
                                : new SafeSingleChest("minecraft:chest", "Chest");
        this.plugin = plugin;
    }
    @Override public void onOpen(Player player) {
        MenuTrace.window(player, "single onOpen");
        player.setFakeInventoryOpen(true);
        chest.create(player, getTitle());
        player.waitForAck(() -> plugin.getServer().getScheduler().scheduleDelayedTask(plugin,
                () -> openAfterSpawn(player), 2));
    }
    private void openAfterSpawn(Player player) {
        MenuTrace.window(player, "single sending open");
        if (!player.isOnline()) return;
        if (player.getWindowId(this) < 0 || player.getTopWindow().orElse(null) != this) {
            chest.remove(player);
            return;
        }
        Vector3 position = chest.getLastPositions(player).stream().findFirst().orElse(null);
        if (position == null) {
            plugin.getLogger().warning("KubixMENU: fake chest was not prepared for " + player.getName());
            player.removeWindow(this);
            return;
        }
        ContainerOpenPacket packet = new ContainerOpenPacket();
        packet.setContainerID((byte)player.getWindowId(this));
        packet.setContainerType(getType());
        packet.setPosition(Vector3i.from(position.getFloorX(), position.getFloorY(), position.getFloorZ()));
        MenuOpenDispatcher.start(player, packet, this, plugin);
        getViewers().add(player);
        sendContents(player);
    }
    @Override public void onClose(Player player) {
        MenuTrace.window(player, "single onClose");
        super.onClose(player);
        player.waitForAck(() -> plugin.getServer().getScheduler().scheduleDelayedTask(plugin, () -> {
            if (player.isOnline()) chest.remove(player);
        }, 1));
    }
}
