package fr.fastedit.command;

import org.powernukkitx.Player;
import fr.fastedit.session.Session;

/** {@code //chunkinfo} — chunk coordinates, block under the feet and world name. */
public class ChunkInfoCommand extends FeCommand {
    public ChunkInfoCommand() { super("chunkinfo", "Show the chunk you are standing in.");
        params();
    }

    @Override
    protected boolean run(Player p, Session session, String[] args) {
        int cx = p.getFloorX() >> 4;
        int cz = p.getFloorZ() >> 4;
        String block = "?";
        try {
            var st = p.getLevel().getBlockStateAt(p.getFloorX(), p.getFloorY(), p.getFloorZ());
            if (st != null) block = st.getIdentifier();
        } catch (Throwable ignored) { }
        p.sendMessage("§dFastEdit §7| chunk §f" + cx + ", " + cz
            + " §7| block §f" + block
            + " §7| pos §f" + p.getFloorX() + ", " + p.getFloorY() + ", " + p.getFloorZ()
            + " §7| world §f" + p.getLevel().getName());
        return true;
    }
}
