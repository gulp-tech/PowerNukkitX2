package fr.fastedit.command;

import org.powernukkitx.Player;
import fr.fastedit.session.Session;

/** {@code //load <name>} — WorldEdit-style alias for {@code //schem load}. */
public class LoadCommand extends FeCommand {
    public LoadCommand() { super("load", "Load a schematic into the clipboard (//schem load).");
        params(txt("name", false));
    }

    @Override
    protected boolean run(Player p, Session session, String[] args) {
        require(args.length >= 1, "usage: //load <name>");
        SchemCommand.doLoad(p, session, args[0]);
        return true;
    }
}
