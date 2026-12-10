package ru.kubixmc.kubixmenu;

import org.powernukkitx.Player;
import org.powernukkitx.inventory.fake.SingleFakeBlock;
import org.powernukkitx.math.Vector3;
import org.powernukkitx.nbt.tag.CompoundTag;

/** Correct the block-entity ID passed by the supplied PNX SingleFakeBlock. */
final class SafeSingleChest extends SingleFakeBlock {
    SafeSingleChest(String blockId, String tileId) { super(blockId, tileId); }
    @Override public void create(Player player, String title) {
        FakeChestOwnership.claim(player, this, new java.util.HashSet<>(getPlacePositions(player)));
        FakeChestOwnership.beginSingle(player);
        try { super.create(player, title); }
        finally { FakeChestOwnership.endSingle(); }
        FakeChestOwnership.claim(player, this, getLastPositions(player));
    }
    @Override public void remove(Player player) {
        FakeChestOwnership.restore(player, this, getLastPositions(player));
        lastPositions.remove(player);
    }
    @Override protected CompoundTag getBlockEntityDataAt(Vector3 pos, String title) {
        return super.getBlockEntityDataAt(pos, title).putString("id", "Chest");
    }
}
