package fr.fastedit.command;

import fr.fastedit.block.Pattern;
import fr.fastedit.edit.EditEngine;
import fr.fastedit.math.Region;
import fr.fastedit.math.Vec3;
import fr.fastedit.session.Session;
import fr.fastedit.shape.Shapes;
import org.powernukkitx.Player;
import org.powernukkitx.block.Block;
import org.powernukkitx.block.BlockAir;
import org.powernukkitx.level.Level;
import org.powernukkitx.level.Position;

/**
 * {@code //overlay <pattern>} — place the pattern on top of the highest solid
 * block of every column inside the selection (WorldEdit's //overlay).
 */
public class OverlayCommand extends FeCommand {
    public OverlayCommand() {
        super("overlay", "Place a block on top of each column in the selection.");
        params(block("pattern", false));
    }

    @Override
    protected boolean run(Player p, Session session, String[] args) {
        require(session.hasSelection(), "no selection");
        require(args.length >= 1, "usage: //overlay <pattern>");
        Pattern pattern = Pattern.parse(args[0]);

        Region region = session.region();
        Level level = session.level();
        int minX = region.min().x(), minZ = region.min().z();
        int maxX = region.max().x(), maxZ = region.max().z();
        int minY = region.min().y(), maxY = region.max().y();
        EditEngine.get().submit(p.getUniqueId(), level,
            es -> {
                for (int x = minX; x <= maxX; x++) {
                    for (int z = minZ; z <= maxZ; z++) {
                        for (int y = maxY; y >= minY; y--) {
                            Block block = level.getBlock(new Position(x, y, z, level));
                            if (!(block instanceof BlockAir)) {
                                if (y < maxY) es.plan(new Vec3(x, y + 1, z), pattern);
                                break;
                            }
                        }
                    }
                }
            },
            n -> p.sendMessage("§dFastEdit §7| overlaid §f" + n + "§7 blocks."),
            t -> p.sendMessage("§c[FastEdit] " + describe(t)),
            session.undo());
        return true;
    }
}
