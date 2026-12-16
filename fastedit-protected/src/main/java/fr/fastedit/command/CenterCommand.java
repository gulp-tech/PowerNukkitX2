package fr.fastedit.command;

import fr.fastedit.block.Pattern;
import fr.fastedit.edit.EditEngine;
import fr.fastedit.math.Region;
import fr.fastedit.math.Vec3;
import fr.fastedit.session.Session;
import org.powernukkitx.Player;

/** {@code //center <pattern>} — set the centre block of the selection. */
public class CenterCommand extends FeCommand {
    public CenterCommand() {
        super("center", "Set the center block of the selection.");
        params(block("pattern", false));
    }

    @Override
    protected boolean run(Player p, Session session, String[] args) {
        require(session.hasSelection(), "no selection");
        require(args.length >= 1, "usage: //center <pattern>");
        Pattern pattern = Pattern.parse(args[0]);

        Region region = session.region();
        Vec3 center = new Vec3(
            (region.min().x() + region.max().x()) / 2,
            (region.min().y() + region.max().y()) / 2,
            (region.min().z() + region.max().z()) / 2);
        EditEngine.get().submit(p.getUniqueId(), session.level(),
            es -> es.plan(center, pattern),
            n -> p.sendMessage("§dFastEdit §7| set the center block."),
            t -> p.sendMessage("§c[FastEdit] " + describe(t)),
            session.undo());
        return true;
    }
}
