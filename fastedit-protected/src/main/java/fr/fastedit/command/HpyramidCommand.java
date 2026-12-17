package fr.fastedit.command;

import org.powernukkitx.Player;
import fr.fastedit.block.Pattern;
import fr.fastedit.edit.EditEngine;
import fr.fastedit.math.Vec3;
import fr.fastedit.session.Session;
import fr.fastedit.shape.Shapes;

/** {@code //hpyramid <pattern> <size>} — hollow pyramid (WorldEdit-style). */
public class HpyramidCommand extends FeCommand {
    public HpyramidCommand() { super("hpyramid", "Hollow pyramid at your feet.");
        params(block("pattern", false), num("size", false));
    }

    @Override
    protected boolean run(Player p, Session session, String[] args) {
        require(args.length >= 2, "usage: //hpyramid <pattern> <size>");
        Pattern pattern = Pattern.parse(args[0]);
        int size = Integer.parseInt(args[1]);
        Vec3 base = new Vec3(p.getFloorX(), p.getFloorY(), p.getFloorZ());
        EditEngine.get().submit(p.getUniqueId(), p.getLevel(),
            es -> Shapes.pyramid(base, size, true, v -> es.plan(v, pattern)),
            n -> p.sendMessage("§dFastEdit §7| hpyramid §f" + n + "§7 blocks."),
            t -> p.sendMessage("§c[FastEdit] " + describe(t)),
            session.undo());
        return true;
    }
}
