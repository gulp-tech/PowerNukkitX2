package fr.fastedit.command;

import org.powernukkitx.Player;
import fr.fastedit.session.Session;

/** {@code //ceil [height=2]} — teleport to the ceiling of the current cave/room. */
public class CeilCommand extends FeCommand {
    public CeilCommand() { super("ceil", "Teleport to the ceiling above you.");
        params(num("height", true));
    }

    @Override
    protected boolean run(Player p, Session session, String[] args) {
        int height = args.length > 0 ? ExpandCommand.parseInt(args[0], "height") : 2;
        require(height >= 2, "height must be >= 2 (feet + head clearance)");
        require(height <= 16, "height must be <= 16");
        var level = p.getLevel();
        var b = NavSupport.ceilingAbove(level, NavSupport.eye(p), 64);
        require(b != null, "no ceiling above found within 64 blocks");
        int target = b.getFloorY() - height;
        require(target > p.getFloorY(), "no headroom between you and the ceiling");
        require(NavSupport.freeColumn(level, p.getFloorX(), target, p.getFloorZ()),
            "no free spot under the ceiling");
        NavSupport.tp(p, p.getFloorX() + 0.5, target, p.getFloorZ() + 0.5);
        p.sendMessage("§dFastEdit §7| ceiling at §f" + b.getFloorY() + " §7— standing at §f" + target);
        return true;
    }
}
