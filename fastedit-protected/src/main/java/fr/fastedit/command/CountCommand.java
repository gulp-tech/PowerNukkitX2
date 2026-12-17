package fr.fastedit.command;

import org.powernukkitx.Player;
import fr.fastedit.block.Mask;
import fr.fastedit.math.Region;
import fr.fastedit.session.Session;

/**
 * {@code //count [mask]} — count blocks in the selection matching the mask
 * (default: everything except air, i.e. {@code #solid}).
 * Read-only, so it runs synchronously and writes nothing.
 */
public class CountCommand extends FeCommand {
    public CountCommand() { super("count", "Count blocks in the selection matching a mask.");
        params(block("mask", true));
    }

    @Override
    protected boolean run(Player p, Session session, String[] args) {
        require(session.hasSelection(), "no selection — set pos1/pos2 first");
        Mask mask = Mask.parse(args.length > 0 ? args[0] : "#solid");
        Region r = session.region();
        var level = session.level();
        long n = 0;
        for (var v : r) {
            if (mask.matches(level, v)) n++;
        }
        p.sendMessage("§dFastEdit §7| count: §f" + n + " §7of §f" + r.volume() + " §7blocks");
        return true;
    }
}
