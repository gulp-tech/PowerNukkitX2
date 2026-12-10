package ru.kubixmc.kubixmenu;

import org.powernukkitx.inventory.fake.DoubleFakeBlock;
import org.powernukkitx.math.Vector3;
import org.powernukkitx.nbt.tag.CompoundTag;

/** Keep paired coordinates and the title, but send the correct block-entity ID. */
final class SafeDoubleChest extends DoubleFakeBlock {
    SafeDoubleChest(String blockId, String tileId) { super(blockId, tileId); }
    @Override protected CompoundTag getBlockEntityDataAt(Vector3 pos, String title) {
        return super.getBlockEntityDataAt(pos, title).putString("id", "Chest");
    }
}
