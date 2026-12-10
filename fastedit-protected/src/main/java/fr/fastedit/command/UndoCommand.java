package fr.fastedit.command;

import org.powernukkitx.Player;
import fr.fastedit.edit.EditEngine;
import fr.fastedit.session.Session;

public class UndoCommand extends FeCommand {
    public UndoCommand() { super("undo", "Undo the last edit (whole structure).");
        params(num("times", true));
    }

    @Override
    protected boolean run(Player p, Session session, String[] args) {
        int times = args.length > 0 ? Math.max(1, Integer.parseInt(args[0])) : 1;
        undoTimes(p, session, times, 0, 0);
        return true;
    }

    /** Sequential steps: each undo validates and applies before the next starts. */
    private void undoTimes(Player p, Session session, int left, long total, int steps) {
        if (left == 0) {
            p.sendMessage("§dFastEdit §7| undone §f" + total + "§7 blocks in §f" + steps + "§7 step(s).");
            return;
        }
        EditEngine.get().undo(p.getUniqueId(), session.undo(),
            n -> undoTimes(p, session, left - 1, total + n, steps + 1),
            err -> {
                if ("nothing to undo".equals(err)) {
                    p.sendMessage(steps > 0
                        ? "§dFastEdit §7| undone §f" + total + "§7 blocks in §f" + steps + "§7 step(s)."
                        : "§dFastEdit §7| nothing to undo.");
                } else {
                    p.sendMessage("§c[FastEdit] " + err);
                }
            });
    }
}
