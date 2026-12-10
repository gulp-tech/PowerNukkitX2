package fr.fastedit.command;

import org.powernukkitx.Player;
import fr.fastedit.edit.EditEngine;
import fr.fastedit.session.Session;

public class RedoCommand extends FeCommand {
    public RedoCommand() { super("redo", "Redo the last undone edit (whole structure).");
        params(num("times", true));
    }

    @Override
    protected boolean run(Player p, Session session, String[] args) {
        int times = args.length > 0 ? Math.max(1, Integer.parseInt(args[0])) : 1;
        redoTimes(p, session, times, 0, 0);
        return true;
    }

    /** Sequential steps: each redo validates and applies before the next starts. */
    private void redoTimes(Player p, Session session, int left, long total, int steps) {
        if (left == 0) {
            p.sendMessage("§dFastEdit §7| redone §f" + total + "§7 blocks in §f" + steps + "§7 step(s).");
            return;
        }
        EditEngine.get().redo(p.getUniqueId(), session.undo(),
            n -> redoTimes(p, session, left - 1, total + n, steps + 1),
            err -> {
                if ("nothing to redo".equals(err)) {
                    p.sendMessage(steps > 0
                        ? "§dFastEdit §7| redone §f" + total + "§7 blocks in §f" + steps + "§7 step(s)."
                        : "§dFastEdit §7| nothing to redo.");
                } else {
                    p.sendMessage("§c[FastEdit] " + err);
                }
            });
    }
}
