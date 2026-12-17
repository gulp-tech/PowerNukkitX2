package fr.fastedit.command;

import org.powernukkitx.Player;
import fr.fastedit.math.Region;
import fr.fastedit.session.Session;

/** {@code //volume} — number of blocks inside the selection. */
public class VolumeCommand extends FeCommand {
    public VolumeCommand() { super("volume", "Show the volume of the selection.");
        params();
    }

    @Override
    protected boolean run(Player p, Session session, String[] args) {
        require(session.hasSelection(), "no selection — set pos1/pos2 first");
        Region r = session.region();
        p.sendMessage("§dFastEdit §7| volume: §f" + r.volume() + " §7blocks");
        return true;
    }
}
