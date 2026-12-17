package fr.fastedit.command;

import org.powernukkitx.Player;
import fr.fastedit.block.Mask;
import fr.fastedit.block.Pattern;
import fr.fastedit.edit.EditEngine;
import fr.fastedit.math.Vec3;
import fr.fastedit.session.Session;

/** {@code //replacenear <radius> <mask> <pattern>} — replace in a sphere around the player. */
public class ReplaceNearCommand extends FeCommand {
    public ReplaceNearCommand() { super("replacenear", "Replace blocks in a sphere around you.");
        params(num("radius", false), block("mask", false), block("pattern", false));
    }

    @Override
    protected boolean run(Player p, Session session, String[] args) {
        require(args.length >= 3, "usage: //replacenear <radius> <mask> <pattern>");
        int radius = ExpandCommand.parseInt(args[0], "radius");
        require(radius >= 1, "radius must be >= 1");
        require(radius <= 128, "radius must be <= 128");
        Mask mask = Mask.parse(args[1]);
        Pattern pattern = Pattern.parse(args[2]);
        int cx = p.getFloorX(), cy = p.getFloorY(), cz = p.getFloorZ();
        int r2 = radius * radius;
        EditEngine.get().submit(p.getUniqueId(), p.getLevel(),
            es -> {
                for (int dy = -radius; dy <= radius; dy++)
                    for (int dz = -radius; dz <= radius; dz++)
                        for (int dx = -radius; dx <= radius; dx++) {
                            if (dx * dx + dy * dy + dz * dz > r2) continue;
                            Vec3 v = new Vec3(cx + dx, cy + dy, cz + dz);
                            if (mask.matches(es.level(), v)) es.plan(v, pattern);
                        }
            },
            n -> p.sendMessage("§dFastEdit §7| replaced §f" + n + "§7 blocks in radius " + radius + "."),
            t -> p.sendMessage("§c[FastEdit] " + describe(t)),
            session.undo());
        return true;
    }
}
