package fr.fastedit.edit;

import org.powernukkitx.block.BlockState;
import fr.fastedit.math.Vec3;

public final class BlockChange {

    public final Vec3 pos;
    public BlockState target;
    public BlockState previous;
    /** Optional Bedrock layer-1 (waterlog) state; null = leave/clear layer 1. */
    public BlockState layer1;
    public BlockState prevLayer1;
    /**
     * True once this change's layer 0 has been written to the chunk by the
     * engine. An aborting job rolls back exactly the written subset, so a
     * compare-before-restore never clobbers blocks it did not touch.
     */
    public boolean written;

    public BlockChange(Vec3 pos, BlockState target) {
        this.pos = pos;
        this.target = target;
    }

    public BlockChange(Vec3 pos, BlockState target, BlockState layer1) {
        this.pos = pos;
        this.target = target;
        this.layer1 = layer1;
    }
}
