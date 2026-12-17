package fr.fastedit.command;

import org.powernukkitx.Player;
import fr.fastedit.block.Pattern;
import fr.fastedit.edit.EditEngine;
import fr.fastedit.session.Session;
import fr.fastedit.shape.Shapes;

/**
 * {@code //mix <pattern> <pattern> [pattern...]} — fill the selection with an
 * equal-chance mix of the given patterns (WorldEdit //mix).
 */
public class MixCommand extends FeCommand {
    public MixCommand() { super("mix", "Fill the selection with an equal mix of patterns.");
        params(block("pattern1", false), block("pattern2", false),
               block("pattern3", true), block("pattern4", true));
    }

    @Override
    protected boolean run(Player p, Session session, String[] args) {
        require(args.length >= 2, "usage: //mix <pattern> <pattern> [pattern...]");
        require(session.hasSelection(), "no selection — set pos1/pos2 first");
        // No weights written → Pattern.parse gives every entry weight 1 (equal odds).
        Pattern pattern = Pattern.parse(String.join(",", args));
        var region = session.region();
        EditEngine.get().submit(p.getUniqueId(), session.level(),
            es -> Shapes.cuboid(region, v -> es.plan(v, pattern)),
            n -> p.sendMessage("§dFastEdit §7| mixed §f" + n + "§7 blocks."),
            t -> p.sendMessage("§c[FastEdit] " + describe(t)),
            session.undo());
        return true;
    }
}
