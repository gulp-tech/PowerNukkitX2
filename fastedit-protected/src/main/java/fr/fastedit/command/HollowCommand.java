package fr.fastedit.command;

import fr.fastedit.block.Pattern;
import fr.fastedit.edit.EditEngine;
import fr.fastedit.math.Region;
import fr.fastedit.session.Session;
import fr.fastedit.shape.Shapes;
import org.powernukkitx.Player;

/**
 * {@code //hollow [thickness] [pattern]} — replace the interior of the
 * selection (leaving a shell of {@code thickness} blocks) with the pattern.
 */
public class HollowCommand extends FeCommand {
    public HollowCommand() {
        super("hollow", "Hollow out the inside of the selection.");
        params(num("thickness", true), block("pattern", true));
    }

    @Override
    protected boolean run(Player p, Session session, String[] args) {
        require(session.hasSelection(), "no selection");
        int idx = 0;
        int parsedThickness = 1;
        if (args.length > 0 && ExpandCommand.isInt(args[0])) {
            parsedThickness = ExpandCommand.parseInt(args[0], "thickness");
            idx = 1;
        }
        final int thickness = parsedThickness;
        Pattern pattern = args.length > idx ? Pattern.parse(args[idx]) : Pattern.single(fr.fastedit.block.Blocks.air());
        require(thickness >= 1, "thickness must be >= 1");

        Region region = session.region();
        int minX = region.min().x(), minY = region.min().y(), minZ = region.min().z();
        int maxX = region.max().x(), maxY = region.max().y(), maxZ = region.max().z();
        EditEngine.get().submit(p.getUniqueId(), session.level(),
            es -> Shapes.cuboid(region, v -> {
                boolean interior = v.x() - minX >= thickness && maxX - v.x() >= thickness
                    && v.y() - minY >= thickness && maxY - v.y() >= thickness
                    && v.z() - minZ >= thickness && maxZ - v.z() >= thickness;
                if (interior) es.plan(v, pattern);
            }),
            n -> p.sendMessage("§dFastEdit §7| hollowed §f" + n + "§7 blocks."),
            t -> p.sendMessage("§c[FastEdit] " + describe(t)),
            session.undo());
        return true;
    }
}
