package fr.fastedit.command;

import org.powernukkitx.Player;
import fr.fastedit.block.Mask;
import fr.fastedit.block.Pattern;
import fr.fastedit.edit.EditEngine;
import fr.fastedit.session.Session;
import fr.fastedit.shape.Shapes;

/** {@code //replaceabove <height> <mask> <pattern>} — replace in the selection above a Y level. */
public class ReplaceAboveCommand extends FeCommand {
    public ReplaceAboveCommand() { super("replaceabove", "Replace blocks above a Y level in the selection.");
        params(num("height", false), block("mask", false), block("pattern", false));
    }

    @Override
    protected boolean run(Player p, Session session, String[] args) {
        require(args.length >= 3, "usage: //replaceabove <height> <mask> <pattern>");
        require(session.hasSelection(), "no selection — set pos1/pos2 first");
        int height = ExpandCommand.parseInt(args[0], "height");
        Mask mask = Mask.parse(args[1]);
        Pattern pattern = Pattern.parse(args[2]);
        var region = session.region();
        EditEngine.get().submit(p.getUniqueId(), session.level(),
            es -> {
                es.setFilter((lvl, v) -> v.y() > height && mask.matches(lvl, v));
                Shapes.cuboid(region, v -> es.plan(v, pattern));
            },
            n -> p.sendMessage("§dFastEdit §7| replaced §f" + n + "§7 blocks above y=" + height + "."),
            t -> p.sendMessage("§c[FastEdit] " + describe(t)),
            session.undo());
        return true;
    }
}
