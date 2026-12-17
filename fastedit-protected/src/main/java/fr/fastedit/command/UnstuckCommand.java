package fr.fastedit.command;

import org.powernukkitx.Player;
import fr.fastedit.session.Session;

/** {@code //unstuck} — move out of solid blocks to the first safe spot above. */
public class UnstuckCommand extends FeCommand {
    public UnstuckCommand() { super("unstuck", "Teleport out of blocks to a safe spot.");
        params();
    }

    @Override
    protected boolean run(Player p, Session session, String[] args) {
        var level = p.getLevel();
        int x = p.getFloorX(), z = p.getFloorZ();
        int feet = p.getFloorY();
        if (NavSupport.freeColumn(level, x, feet, z)) {
            p.sendMessage("§dFastEdit §7| you are not stuck.");
            return true;
        }
        int to = Math.min(feet + 32, level.getMaxHeight() - 2);
        for (int y = feet + 1; y <= to; y++) {
            if (NavSupport.freeColumn(level, x, y, z)) {
                NavSupport.tp(p, x + 0.5, y, z + 0.5);
                p.sendMessage("§dFastEdit §7| unstuck at §f" + y);
                return true;
            }
        }
        throw new IllegalArgumentException("no safe spot found within 32 blocks above");
    }
}
