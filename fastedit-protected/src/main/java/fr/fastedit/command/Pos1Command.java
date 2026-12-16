package fr.fastedit.command;

import org.powernukkitx.Player;
import fr.fastedit.math.Vec3;
import fr.fastedit.session.Session;

public class Pos1Command extends FeCommand {
    public Pos1Command() { super("pos1", "Set position 1 to where you stand, or //pos1 <x> <y> <z>.");
        params(num("x", true), num("y", true), num("z", true));
    }

    @Override
    protected boolean run(Player p, Session session, String[] args) {
        Vec3 v = resolve(p, args, "pos1");
        session.setPos1(p.getLevel(), v);
        p.sendMessage("§dFastEdit §7| §fpos1 §7-> §a" + v);
        return true;
    }

    /** No arguments = where you stand; three arguments = explicit coordinates. */
    static Vec3 resolve(Player p, String[] args, String which) {
        if (args.length == 0) {
            return new Vec3(p.getFloorX(), p.getFloorY(), p.getFloorZ());
        }
        if (args.length == 3) {
            try {
                return new Vec3(Integer.parseInt(args[0]), Integer.parseInt(args[1]), Integer.parseInt(args[2]));
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("usage: //" + which + " <x> <y> <z> (integers)");
            }
        }
        throw new IllegalArgumentException("usage: //" + which + " <x> <y> <z> (or no arguments for where you stand)");
    }
}
