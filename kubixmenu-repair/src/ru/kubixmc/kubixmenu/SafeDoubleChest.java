package ru.kubixmc.kubixmenu;

import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import org.cloudburstmc.math.vector.Vector3i;
import org.cloudburstmc.protocol.bedrock.packet.BlockActorDataPacket;
import org.cloudburstmc.protocol.bedrock.packet.UpdateBlockPacket;
import org.powernukkitx.Player;
import org.powernukkitx.inventory.fake.DoubleFakeBlock;
import org.powernukkitx.math.Vector3;
import org.powernukkitx.nbt.tag.CompoundTag;
import org.powernukkitx.utils.RuntimeBlockDefinition;

/** Construct a paired fake chest like real PNX chest block entities. */
final class SafeDoubleChest extends DoubleFakeBlock {
    SafeDoubleChest(String blockId, String tileId) { super(blockId, tileId); }

    @Override protected CompoundTag getBlockEntityDataAt(Vector3 pos, String title) {
        // PNX real double-chest spawn NBT includes pairlead on both halves.
        return super.getBlockEntityDataAt(pos, title).putString("id", "Chest")
                .putBoolean("pairlead", isLead(pos));
    }

    private static boolean isLead(Vector3 pos) { return (pos.getFloorX() & 1) != 0; }

    @Override public void create(Player player, String title) {
        HashSet<Vector3> positions = createAndGetLastPositions(player);
        positions.addAll(getPlacePositions(player));
        FakeChestOwnership.claim(player, this, positions);
        // Send both blocks before either block actor; a client can then resolve
        // each actor's paired position when it handles the actor data.
        for (Vector3 pos : positions) {
            UpdateBlockPacket packet = new UpdateBlockPacket();
            packet.setBlockPosition(toPosition(pos));
            packet.setDefinition(new RuntimeBlockDefinition(this.block.getRuntimeId()));
            packet.getFlags().add(UpdateBlockPacket.Flag.NETWORK);
            player.sendPacket(packet);
        }
        for (Vector3 pos : positions) {
            BlockActorDataPacket packet = new BlockActorDataPacket();
            packet.setBlockPosition(toPosition(pos));
            packet.setActorDataTags(getBlockEntityDataAt(pos, title).toNetwork());
            player.sendPacket(packet);
        }
    }

    @Override public void remove(Player player) {
        FakeChestOwnership.restore(player, this, getLastPositions(player));
        lastPositions.remove(player);
    }

    // The original plugin opens the first element returned by this method.
    // Ensure it opens the same half marked as the pair's lead, not HashSet order.
    @Override public HashSet<Vector3> getLastPositions(Player player) {
        List<Vector3> positions = super.getLastPositions(player).stream()
                .sorted((a, b) -> Boolean.compare(isLead(b), isLead(a))).toList();
        return new LinkedHashSet<>(positions);
    }

    private static Vector3i toPosition(Vector3 pos) {
        return Vector3i.from(pos.getFloorX(), pos.getFloorY(), pos.getFloorZ());
    }
}
