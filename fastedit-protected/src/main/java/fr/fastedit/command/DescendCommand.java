package fr.fastedit.command;

import org.powernukkitx.Player;
import fr.fastedit.session.Session;

/** {@code //descend} — drop through the floor to the room below. */
public class DescendCommand extends FeCommand {
    public DescendCommand() { super("descend", "Go down through the floor to the room below.");
        params();
    }

    @Override
    protected boolean run(Player p, Session session, String[] args) {
        var level = p.getLevel();
        int x = p.getFloorX(), z = p.getFloorZ();
        int from = p.getFloorY() - 2;
        int to = Math.max(from - 32, level.getMinHeight() + 1);
        for (int y = from; y >= to; y--) {
            if (NavSupport.freeColumn(level, x, y, z)
                && !NavSupport.freeColumn(level, x, y - 1, z)) {
                NavSupport.tp(p, x + 0.5, y, z + 0.5);
                p.sendMessage("§dFastEdit §7| descended to §f" + y);
                return true;
            }
        }
        throw new IllegalArgumentException("no floor below found within 32 blocks");
    }
}
