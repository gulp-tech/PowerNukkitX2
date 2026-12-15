package fr.fastedit.command;

import fr.fastedit.math.Region;
import fr.fastedit.math.Vec3;
import fr.fastedit.session.Session;
import org.powernukkitx.Player;

/** {@code //shift <amount> <direction>} — move the selection without moving blocks. */
public class ShiftCommand extends FeCommand {
    public ShiftCommand() {
        super("shift", "Move the selection without moving blocks.");
        params(num("amount", false),
            enm("direction", false, "me", "north", "south", "east", "west", "up", "down"));
    }

    @Override
    protected boolean run(Player p, Session session, String[] args) {
        require(session.hasSelection(), "no selection");
        require(args.length >= 2, "usage: //shift <amount> <direction>");
        int amount = ExpandCommand.parseInt(args[0], "amount");
        require(amount != 0, "amount must not be 0");
        Vec3 dir = ExpandCommand.parseDir(p, args[1]);

        Region moved = session.region().shifted(dir.x() * amount, dir.y() * amount, dir.z() * amount);
        session.setPos1(session.level(), moved.min());
        session.setPos2(session.level(), moved.max());
        p.sendMessage("§dFastEdit §7| shifted selection by §f" + amount
            + "§7 blocks §f" + ExpandCommand.dirName(dir) + "§7.");
        return true;
    }
}
