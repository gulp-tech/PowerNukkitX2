package fr.fastedit.command;

import fr.fastedit.block.Blocks;
import fr.fastedit.block.Pattern;
import fr.fastedit.edit.EditEngine;
import fr.fastedit.session.Session;
import org.powernukkitx.Player;
import org.powernukkitx.block.Block;
import org.powernukkitx.block.BlockFlowingLava;
import org.powernukkitx.block.BlockState;

/** {@code //fixlava <radius>} — turn flowing lava back into still lava. */
public class FixLavaCommand extends FeCommand {
    public FixLavaCommand() {
        super("fixlava", "Turn flowing lava into still lava.");
        params(num("radius", false));
    }

    @Override
    protected boolean run(Player p, Session session, String[] args) {
        require(args.length >= 1, "usage: //fixlava <radius>");
        int radius = ExpandCommand.parseInt(args[0], "radius");
        require(radius >= 1, "radius must be >= 1");
        require(radius <= 128, "radius must be <= 128");
        BlockState still = Blocks.state("minecraft:lava");
        require(still != null, "lava block unavailable");

        var cells = new java.util.ArrayList<fr.fastedit.math.Vec3>();
        var level = p.getLevel();
        require(level != null, "no world");
        FixWaterCommand.forEachInRadius(p, radius, pos -> {
            Block block = level.getBlock(pos);
            if (block instanceof BlockFlowingLava) cells.add(new fr.fastedit.math.Vec3(pos.getFloorX(), pos.getFloorY(), pos.getFloorZ()));
        });
        if (cells.isEmpty()) {
            p.sendMessage("§dFastEdit §7| no flowing lava found.");
            return true;
        }
        Pattern pattern = Pattern.single(still);
        EditEngine.get().submit(p.getUniqueId(), level,
            es -> cells.forEach(v -> es.plan(v, pattern)),
            n -> p.sendMessage("§dFastEdit §7| fixed §f" + n + "§7 blocks of lava."),
            t -> p.sendMessage("§c[FastEdit] " + describe(t)),
            session.undo());
        return true;
    }
}
