package fr.fastedit.command;

import fr.fastedit.math.Region;
import fr.fastedit.math.Vec3;
import fr.fastedit.session.Session;
import org.powernukkitx.Player;

/** {@code //contract <amount> <direction>} — shrink the selection from one side. */
public class ContractCommand extends FeCommand {
    public ContractCommand() {
        super("contract", "Shrink the selection from the given direction.");
        params(num("amount", false),
            enm("direction", false, "me", "north", "south", "east", "west", "up", "down"));
    }

    @Override
    protected boolean run(Player p, Session session, String[] args) {
        require(session.hasSelection(), "no selection");
        require(args.length >= 2, "usage: //contract <amount> <direction>");
        int amount = ExpandCommand.parseInt(args[0], "amount");
        require(amount > 0, "amount must be > 0");
        Vec3 dir = ExpandCommand.parseDir(p, args[1]);

        Region r = session.region();
        int x0 = r.min().x(), y0 = r.min().y(), z0 = r.min().z();
        int x1 = r.max().x(), y1 = r.max().y(), z1 = r.max().z();
        // The face the direction points at moves inwards by `amount`.
        if (dir.x() > 0) x1 -= amount; else if (dir.x() < 0) x0 += amount;
        if (dir.y() > 0) y1 -= amount; else if (dir.y() < 0) y0 += amount;
        if (dir.z() > 0) z1 -= amount; else if (dir.z() < 0) z0 += amount;
        require(x0 <= x1 && y0 <= y1 && z0 <= z1, "amount is larger than the selection");

        Region shrunk = new Region(new Vec3(x0, y0, z0), new Vec3(x1, y1, z1));
        session.setPos1(session.level(), shrunk.min());
        session.setPos2(session.level(), shrunk.max());
        p.sendMessage("§dFastEdit §7| contracted selection by §f" + amount
            + "§7 blocks §f" + ExpandCommand.dirName(dir) + "§7 (now §f"
            + shrunk.width() + "×" + shrunk.height() + "×" + shrunk.length() + "§7).");
        return true;
    }
}
