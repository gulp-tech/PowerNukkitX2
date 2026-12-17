package fr.fastedit.command;

import org.powernukkitx.Player;
import fr.fastedit.session.Session;

/** {@code //jumpto} — teleport on top of the block you are looking at. */
public class JumptoCommand extends FeCommand {
    public JumptoCommand() { super("jumpto", "Teleport on top of the block you are looking at.");
        params();
    }

    @Override
    protected boolean run(Player p, Session session, String[] args) {
        var start = NavSupport.eye(p);
        var dir = NavSupport.lookVec(p);
        var end = NavSupport.step(start, dir, 64);
        var hits = p.getLevel().raycastBlocks(start, end, true, false, 0.5, false, false, true);
        require(!hits.isEmpty(), "no block in sight");
        var b = hits.get(0);
        int x = b.getFloorX(), y = b.getFloorY(), z = b.getFloorZ();
        require(NavSupport.freeColumn(p.getLevel(), x, y + 1, z),
            "no room on top of the target block");
        NavSupport.tp(p, x + 0.5, y + 1, z + 0.5);
        p.sendMessage("§dFastEdit §7| jumped to §f" + x + ", " + (y + 1) + ", " + z);
        return true;
    }
}
