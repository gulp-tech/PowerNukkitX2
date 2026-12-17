package fr.fastedit.command;

import org.powernukkitx.Player;
import fr.fastedit.block.Pattern;
import fr.fastedit.edit.EditEngine;
import fr.fastedit.math.Vec3;
import fr.fastedit.session.Session;
import fr.fastedit.shape.Shapes;

/** {@code //hcyl <pattern> <radius> <height>} — hollow cylinder (WorldEdit-style). */
public class HcylCommand extends FeCommand {
    public HcylCommand() { super("hcyl", "Hollow cylinder at your feet.");
        params(block("pattern", false), dec("radius", false), num("height", false));
    }

    @Override
    protected boolean run(Player p, Session session, String[] args) {
        require(args.length >= 3, "usage: //hcyl <pattern> <radius> <height>");
        Pattern pattern = Pattern.parse(args[0]);
        double radius = Double.parseDouble(args[1]);
        int height = Integer.parseInt(args[2]);
        Vec3 base = new Vec3(p.getFloorX(), p.getFloorY(), p.getFloorZ());
        EditEngine.get().submit(p.getUniqueId(), p.getLevel(),
            es -> Shapes.cylinder(base, radius, height, true, v -> es.plan(v, pattern)),
            n -> p.sendMessage("§dFastEdit §7| hcyl §f" + n + "§7 blocks."),
            t -> p.sendMessage("§c[FastEdit] " + describe(t)),
            session.undo());
        return true;
    }
}
