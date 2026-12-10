package ru.kubixmc.kubixmenu;

import org.powernukkitx.inventory.fake.SingleFakeBlock;
import org.powernukkitx.math.Vector3;
import org.powernukkitx.nbt.tag.CompoundTag;

/** Correct the block-entity ID passed by the supplied PNX SingleFakeBlock. */
final class SafeSingleChest extends SingleFakeBlock {
    SafeSingleChest(String blockId, String tileId) { super(blockId, tileId); }
    @Override protected CompoundTag getBlockEntityDataAt(Vector3 pos, String title) {
        return super.getBlockEntityDataAt(pos, title).putString("id", "Chest");
    }
}
