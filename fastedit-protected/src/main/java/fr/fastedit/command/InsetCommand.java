package fr.fastedit.command;

import org.powernukkitx.Player;
import fr.fastedit.session.Session;

/** {@code //inset <amount|x,y,z>} — shrink the selection box on the given axes. */
public class InsetCommand extends FeCommand {
    public InsetCommand() { super("inset", "Shrink the selection box (//inset <amount|x,y,z>).");
        params(txt("amount", false));
    }

    @Override
    protected boolean run(Player p, Session session, String[] args) {
        require(args.length >= 1, "usage: //inset <amount>  or  //inset <x,y,z>");
        OutsetCommand.grow(p, session, args[0], false);
        return true;
    }
}
