package fr.fastedit.command;

import org.powernukkitx.Player;
import fr.fastedit.session.Session;

/** {@code //ascend} — go up through the ceiling to the floor above. */
public class AscendCommand extends FeCommand {
    public AscendCommand() { super("ascend", "Go up through the ceiling to the next floor.");
        params();
    }

    @Override
    protected boolean run(Player p, Session session, String[] args) {
        var level = p.getLevel();
        int x = p.getFloorX(), z = p.getFloorZ();
        int from = p.getFloorY() + 1;
        int to = Math.min(from + 32, level.getMaxHeight() - 2);
        for (int y = from; y <= to; y++) {
            // Standing spot: feet and head free, floor solid right below.
            if (NavSupport.freeColumn(level, x, y, z)
                && !NavSupport.freeColumn(level, x, y - 1, z)) {
                NavSupport.tp(p, x + 0.5, y, z + 0.5);
                p.sendMessage("§dFastEdit §7| ascended to §f" + y);
                return true;
            }
        }
        throw new IllegalArgumentException("no floor above found within 32 blocks");
    }
}
