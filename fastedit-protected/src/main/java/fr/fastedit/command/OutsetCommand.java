package fr.fastedit.command;

import org.powernukkitx.Player;
import fr.fastedit.math.Region;
import fr.fastedit.math.Vec3;
import fr.fastedit.session.Session;

/**
 * {@code //outset <amount|x,y,z>} — grow the selection box on the given axes.
 * Shared by //outset and //inset (which just swaps the sign).
 */
public class OutsetCommand extends FeCommand {
    public OutsetCommand() { super("outset", "Grow the selection box (//outset <amount|x,y,z>).");
        params(txt("amount", false));
    }

    @Override
    protected boolean run(Player p, Session session, String[] args) {
        require(args.length >= 1, "usage: //outset <amount>  or  //outset <x,y,z>");
        grow(p, session, args[0], true);
        return true;
    }

    /** {@code grow=true} expands, {@code grow=false} shrinks (//inset). */
    static void grow(Player p, Session session, String arg, boolean grow) {
        require(session.hasSelection(), "no selection — set pos1/pos2 first");
        int[] d = parseOffsets(arg);
        Region r = session.region();
        int x0 = r.min().x(), y0 = r.min().y(), z0 = r.min().z();
        int x1 = r.max().x(), y1 = r.max().y(), z1 = r.max().z();
        int sx = grow ? -d[0] : d[0];
        int sy = grow ? -d[1] : d[1];
        int sz = grow ? -d[2] : d[2];
        x0 += sx; y0 += sy; z0 += sz;
        x1 -= sx; y1 -= sy; z1 -= sz;
        require(x0 <= x1 && y0 <= y1 && z0 <= z1,
            grow ? "offset too large for the level" : "inset too large — selection would be empty");
        var level = session.level();
        int minY = level.getMinHeight(), maxY = level.getMaxHeight() - 1;
        y0 = Math.max(y0, minY); y1 = Math.min(y1, maxY);
        require(y0 <= y1, "inset too large — selection would be empty");
        Vec3 min = new Vec3(x0, y0, z0);
        Vec3 max = new Vec3(x1, y1, z1);
        session.setPos1(level, min);
        session.setPos2(level, max);
        Region nr = session.region();
        p.sendMessage("§dFastEdit §7| §f" + min + " §7-> §f" + max
            + " §7(" + nr.width() + "×" + nr.height() + "×" + nr.length() + ")");
    }

    /** {@code 5} → all axes; {@code 1,2,3} → per-axis x,y,z. */
    static int[] parseOffsets(String s) {
        String t = s.trim();
        try {
            if (t.contains(",")) {
                String[] parts = t.split(",");
                require(parts.length == 3, "expected <x,y,z>");
                int x = Integer.parseInt(parts[0].trim());
                int y = Integer.parseInt(parts[1].trim());
                int z = Integer.parseInt(parts[2].trim());
                require(x >= 0 && y >= 0 && z >= 0, "offsets must be >= 0");
                return new int[]{x, y, z};
            }
            int a = Integer.parseInt(t);
            require(a >= 0, "offset must be >= 0");
            return new int[]{a, a, a};
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("invalid offset: " + s + " (use <amount> or <x,y,z>)");
        }
    }
}
