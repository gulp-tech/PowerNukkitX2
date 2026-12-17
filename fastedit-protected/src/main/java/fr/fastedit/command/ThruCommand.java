package fr.fastedit.command;

import org.powernukkitx.Player;
import fr.fastedit.session.Session;

/** {@code //thru} — pass through the wall you are facing and land in the air beyond it. */
public class ThruCommand extends FeCommand {
    public ThruCommand() { super("thru", "Teleport through the wall you are facing.");
        params();
    }

    @Override
    protected boolean run(Player p, Session session, String[] args) {
        var start = NavSupport.eye(p);
        var dir = NavSupport.lookVec(p);
        var level = p.getLevel();
        boolean crossed = false;
        for (double t = 0.5; t <= 48; t += 0.25) {
            var pos = NavSupport.step(start, dir, t);
            int x = (int) Math.floor(pos.x);
            int y = (int) Math.floor(pos.y);
            int z = (int) Math.floor(pos.z);
            if (NavSupport.freeColumn(level, x, y, z)) {
                if (crossed) {
                    NavSupport.tp(p, x + 0.5, y, z + 0.5);
                    p.sendMessage("§dFastEdit §7| passed through to §f" + x + ", " + y + ", " + z);
                    return true;
                }
            } else {
                crossed = true;
            }
        }
        throw new IllegalArgumentException(crossed
            ? "no open space found beyond the wall"
            : "no wall in sight");
    }
}
