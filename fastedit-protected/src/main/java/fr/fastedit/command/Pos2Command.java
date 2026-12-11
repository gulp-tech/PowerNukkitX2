package fr.fastedit.command;

import org.powernukkitx.Player;
import fr.fastedit.math.Vec3;
import fr.fastedit.session.Session;

public class Pos2Command extends FeCommand {
    public Pos2Command() { super("pos2", "Set position 2 to where you stand, or //pos2 <x> <y> <z>.");
        params(num("x", true), num("y", true), num("z", true));
    }

    @Override
    protected boolean run(Player p, Session session, String[] args) {
        Vec3 v = Pos1Command.resolve(p, args, "pos2");
        session.setPos2(p.getLevel(), v);
        p.sendMessage("§dFastEdit §7| §fpos2 §7-> §a" + v);
        return true;
    }
}
