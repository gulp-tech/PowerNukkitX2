package fr.fastedit.command;

import org.powernukkitx.Player;
import fr.fastedit.math.Vec3;
import fr.fastedit.session.Session;

/** {@code //pos} — set pos1 and pos2 to where you stand (WorldEdit-style). */
public class PosCommand extends FeCommand {
    public PosCommand() { super("pos", "Set pos1 and pos2 to where you stand, or //pos <x> <y> <z>.");
        params(num("x", true), num("y", true), num("z", true));
    }

    @Override
    protected boolean run(Player p, Session session, String[] args) {
        Vec3 v = Pos1Command.resolve(p, args, "pos");
        session.setPos1(p.getLevel(), v);
        session.setPos2(p.getLevel(), v);
        p.sendMessage("§dFastEdit §7| pos1 = pos2 = §a" + v);
        return true;
    }
}
