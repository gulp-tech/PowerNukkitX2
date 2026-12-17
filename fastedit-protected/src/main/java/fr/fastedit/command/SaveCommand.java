package fr.fastedit.command;

import org.powernukkitx.Player;
import fr.fastedit.session.Session;

/** {@code //save <name>} — WorldEdit-style alias for {@code //schem save}. */
public class SaveCommand extends FeCommand {
    public SaveCommand() { super("save", "Save the clipboard as a schematic (//schem save).");
        params(txt("name", false));
    }

    @Override
    protected boolean run(Player p, Session session, String[] args) {
        require(args.length >= 1, "usage: //save <name>");
        SchemCommand.doSave(p, session, args[0]);
        return true;
    }
}
