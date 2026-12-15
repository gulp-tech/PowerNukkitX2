package fr.fastedit.command;

import fr.fastedit.block.Pattern;
import fr.fastedit.edit.EditEngine;
import fr.fastedit.math.Region;
import fr.fastedit.session.Session;
import fr.fastedit.shape.Shapes;
import org.powernukkitx.Player;

/** {@code //faces <pattern>} — set only the six outer faces of the selection. */
public class FacesCommand extends FeCommand {
    public FacesCommand() {
        super("faces", "Set the outer faces of the selection.");
        params(block("pattern", false));
    }

    @Override
    protected boolean run(Player p, Session session, String[] args) {
        require(session.hasSelection(), "no selection");
        require(args.length >= 1, "usage: //faces <pattern>");
        Pattern pattern = Pattern.parse(args[0]);

        Region region = session.region();
        int minX = region.min().x(), minY = region.min().y(), minZ = region.min().z();
        int maxX = region.max().x(), maxY = region.max().y(), maxZ = region.max().z();
        EditEngine.get().submit(p.getUniqueId(), session.level(),
            es -> Shapes.cuboid(region, v -> {
                if (v.x() == minX || v.x() == maxX || v.y() == minY || v.y() == maxY
                    || v.z() == minZ || v.z() == maxZ) es.plan(v, pattern);
            }),
            n -> p.sendMessage("§dFastEdit §7| set faces of §f" + n + "§7 blocks."),
            t -> p.sendMessage("§c[FastEdit] " + describe(t)),
            session.undo());
        return true;
    }
}
