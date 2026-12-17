package fr.fastedit.command;

import org.powernukkitx.Player;
import fr.fastedit.block.Blocks;
import fr.fastedit.edit.EditEngine;
import fr.fastedit.session.Session;
import org.powernukkitx.block.BlockState;

/**
 * {@code //up [height=1]} — teleport up and place a glass block under your
 * feet when there is no floor there yet (classic escape command).
 */
public class UpCommand extends FeCommand {
    public UpCommand() { super("up", "Teleport up, placing glass under your feet if needed.");
        params(num("height", true));
    }

    @Override
    protected boolean run(Player p, Session session, String[] args) {
        int height = args.length > 0 ? ExpandCommand.parseInt(args[0], "height") : 1;
        require(height >= 1, "height must be >= 1");
        require(height <= 32, "height must be <= 32");
        int x = p.getFloorX(), z = p.getFloorZ();
        int dest = p.getFloorY() + height;
        require(NavSupport.freeColumn(p.getLevel(), x, dest, z), "no room above you");

        BlockState glass = Blocks.state("minecraft:glass");
        require(glass != null, "glass block is not available on this server");

        EditEngine.get().submit(p.getUniqueId(), p.getLevel(),
            es -> {
                // Only place glass when the new floor does not exist yet.
                BlockState below = es.level().getBlockStateAt(x, dest - 1, z);
                if (below == null || "minecraft:air".equals(below.getIdentifier())) {
                    es.plan(new fr.fastedit.math.Vec3(x, dest - 1, z),
                        fr.fastedit.block.Pattern.single(glass));
                }
            },
            n -> {
                NavSupport.tp(p, x + 0.5, dest, z + 0.5);
                p.sendMessage("§dFastEdit §7| up §f" + height + " §7block(s).");
            },
            t -> p.sendMessage("§c[FastEdit] " + describe(t)),
            session.undo());
        return true;
    }
}
