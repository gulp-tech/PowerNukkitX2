package fr.fastedit.command;

import org.powernukkitx.Player;
import fr.fastedit.math.Region;
import fr.fastedit.math.Vec3;
import fr.fastedit.session.Session;

/** {@code //expandwand} — grow the selection by 10 blocks in every direction. */
public class ExpandWandCommand extends FeCommand {
    public ExpandWandCommand() { super("expandwand", "Grow the selection by 10 blocks in all directions.");
        params();
    }

    @Override
    protected boolean run(Player p, Session session, String[] args) {
        require(session.hasSelection(), "no selection — set pos1/pos2 first");
        Region r = session.region();
        Vec3 min = new Vec3(r.min().x() - 10, r.min().y() - 10, r.min().z() - 10);
        Vec3 max = new Vec3(r.max().x() + 10, r.max().y() + 10, r.max().z() + 10);
        session.setPos1(session.level(), min);
        session.setPos2(session.level(), max);
        Region nr = session.region();
        p.sendMessage("§dFastEdit §7| §f" + min + " §7-> §f" + max
            + " §7(" + nr.width() + "×" + nr.height() + "×" + nr.length() + ")");
        return true;
    }
}
