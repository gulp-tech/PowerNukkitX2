package fr.fastedit.command;

import fr.fastedit.block.Pattern;
import fr.fastedit.edit.EditEngine;
import fr.fastedit.math.Vec3;
import fr.fastedit.session.Session;
import org.powernukkitx.Player;

import java.util.LinkedHashSet;

/** {@code //line <pattern> [thickness]} — 3D Bresenham line between pos1 and pos2. */
public class LineCommand extends FeCommand {
    public LineCommand() {
        super("line", "Draw a line between pos1 and pos2.");
        params(block("pattern", false), num("thickness", true));
    }

    @Override
    protected boolean run(Player p, Session session, String[] args) {
        require(session.hasSelection(), "no selection");
        require(args.length >= 1, "usage: //line <pattern> [thickness]");
        Pattern pattern = Pattern.parse(args[0]);
        int thickness = args.length >= 2 ? ExpandCommand.parseInt(args[1], "thickness") : 1;
        require(thickness >= 1, "thickness must be >= 1");
        require(thickness <= 16, "thickness must be <= 16");

        Vec3 a = session.region().min();
        Vec3 b = session.region().max();
        int steps = Math.max(Math.abs(b.x() - a.x()),
            Math.max(Math.abs(b.y() - a.y()), Math.abs(b.z() - a.z())));
        int half = (thickness - 1) / 2;
        LinkedHashSet<Vec3> cells = new LinkedHashSet<>();
        for (int i = 0; i <= steps; i++) {
            double t = steps == 0 ? 0 : i / (double) steps;
            int x = (int) Math.round(a.x() + t * (b.x() - a.x()));
            int y = (int) Math.round(a.y() + t * (b.y() - a.y()));
            int z = (int) Math.round(a.z() + t * (b.z() - a.z()));
            for (int ox = 0; ox < thickness; ox++)
                for (int oy = 0; oy < thickness; oy++)
                    for (int oz = 0; oz < thickness; oz++)
                        cells.add(new Vec3(x + ox - half, y + oy - half, z + oz - half));
        }
        EditEngine.get().submit(p.getUniqueId(), session.level(),
            es -> cells.forEach(v -> es.plan(v, pattern)),
            n -> p.sendMessage("§dFastEdit §7| drew a line of §f" + n + "§7 blocks."),
            t -> p.sendMessage("§c[FastEdit] " + describe(t)),
            session.undo());
        return true;
    }
}
