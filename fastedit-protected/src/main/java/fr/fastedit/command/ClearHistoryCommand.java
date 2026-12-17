package fr.fastedit.command;

import org.powernukkitx.Player;
import fr.fastedit.session.Session;

/** {@code //clearhistory} — drop the whole undo/redo history for this player. */
public class ClearHistoryCommand extends FeCommand {
    public ClearHistoryCommand() { super("clearhistory", "Clear your undo/redo history.");
        params();
    }

    @Override
    protected boolean run(Player p, Session session, String[] args) {
        int dropped = session.undo().undoSize() + session.undo().redoSize();
        session.undo().clear();
        p.sendMessage("§dFastEdit §7| history cleared §7(§f" + dropped + " §7step(s) dropped — //undo is now empty)");
        return true;
    }
}
