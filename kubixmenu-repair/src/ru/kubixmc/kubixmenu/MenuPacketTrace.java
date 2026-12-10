package ru.kubixmc.kubixmenu;

import org.cloudburstmc.protocol.bedrock.packet.BlockActorDataPacket;
import org.cloudburstmc.protocol.bedrock.packet.ContainerClosePacket;
import org.cloudburstmc.protocol.bedrock.packet.ContainerOpenPacket;
import org.cloudburstmc.protocol.bedrock.packet.InventoryContentPacket;
import org.cloudburstmc.protocol.bedrock.packet.UpdateBlockPacket;
import org.powernukkitx.Player;
import org.powernukkitx.event.EventHandler;
import org.powernukkitx.event.EventPriority;
import org.powernukkitx.event.Listener;
import org.powernukkitx.event.server.PacketSendEvent;

/** Diagnostic event observer: observes cancellation, not actual client delivery. */
public final class MenuPacketTrace implements Listener {
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = false)
    public void flagSingleChest(PacketSendEvent event) {
        if (event.getPacket() instanceof UpdateBlockPacket update
                && FakeChestOwnership.spawningSingle(event.getPlayer())
                && FakeChestOwnership.tracks(event.getPlayer(), update.getBlockPosition())) {
            update.getFlags().add(UpdateBlockPacket.Flag.NETWORK);
        }
    }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = false)
    public void onSend(PacketSendEvent event) {
        Player player = event.getPlayer();
        if (player == null || !MenuTrace.recent(player)) return;
        var packet = event.getPacket();
        String details;
        if (packet instanceof UpdateBlockPacket update) {
            if (!FakeChestOwnership.tracks(player, update.getBlockPosition())) return;
            details = "block pos=" + update.getBlockPosition() + " state=" + update.getDefinition().getRuntimeId()
                    + " layer=" + update.getLayer() + " flags=" + update.getFlags();
        } else if (packet instanceof BlockActorDataPacket actor) {
            if (!FakeChestOwnership.tracks(player, actor.getBlockPosition())) return;
            var tag = actor.getActorDataTags();
            details = "actor pos=" + actor.getBlockPosition() + " id=" + tag.getString("id")
                    + " coords=" + tag.getInt("x") + "," + tag.getInt("y") + "," + tag.getInt("z")
                    + " paired=" + tag.containsKey("pairx") + " pairx=" + tag.getInt("pairx")
                    + " pairz=" + tag.getInt("pairz") + " lead=" + tag.getBoolean("pairlead");
        } else if (packet instanceof ContainerOpenPacket open) {
            details = "open id=" + open.getContainerID() + " type=" + open.getContainerType()
                    + " pos=" + open.getPosition() + " actor=" + open.getTargetActorID();
        } else if (packet instanceof ContainerClosePacket close) {
            details = "close id=" + close.getContainerID() + " type=" + close.getContainerType()
                    + " server=" + close.isServerInitiatedClose();
        } else if (packet instanceof InventoryContentPacket content) {
            details = "content id=" + content.getContainerId() + " slots=" + content.getSlots().size();
        } else return;
        player.getServer().getLogger().info("[KubixMENU trace] send t=" + System.currentTimeMillis()
                + " player=" + player.getName() + " cancelled=" + event.isCancelled() + " " + details);
    }
}
