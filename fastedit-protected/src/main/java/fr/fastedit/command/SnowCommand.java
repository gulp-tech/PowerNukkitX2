package fr.fastedit.command;

import org.powernukkitx.Player;
import fr.fastedit.block.Blocks;
import fr.fastedit.block.Pattern;
import fr.fastedit.edit.EditEngine;
import fr.fastedit.math.Vec3;
import fr.fastedit.session.Session;
import org.powernukkitx.block.BlockState;

/**
 * {@code //snow [radius]} — put a snow layer on every exposed top block in a
 * sphere around the player (WorldEdit //snow).
 */
public class SnowCommand extends FeCommand {
    public SnowCommand() { super("snow", "Cover exposed ground with a snow layer near you.");
        params(num("radius", true));
    }

    @Override
    protected boolean run(Player p, Session session, String[] args) {
        int radius = args.length > 0 ? ExpandCommand.parseInt(args[0], "radius") : 10;
        require(radius >= 1, "radius must be >= 1");
        require(radius <= 64, "radius must be <= 64");

        BlockState snow = Blocks.state("minecraft:snow_layer");
        if (snow == null) snow = Blocks.state("minecraft:snow");
        require(snow != null, "snow layer block is not available on this server");
        Pattern layer = Pattern.single(snow);

        int cx = p.getFloorX(), cy = p.getFloorY(), cz = p.getFloorZ();
        int r2 = radius * radius;
        int minY = p.getLevel().getMinHeight(), maxY = p.getLevel().getMaxHeight() - 2;
        int yTop = Math.min(cy + 32, maxY);
        int yBot = Math.max(cy - 32, minY);

        EditEngine.get().submit(p.getUniqueId(), p.getLevel(),
            es -> {
                var level = es.level();
                for (int dx = -radius; dx <= radius; dx++)
                    for (int dz = -radius; dz <= radius; dz++) {
                        if (dx * dx + dz * dz > r2) continue;
                        int x = cx + dx, z = cz + dz;
                        // Topmost non-air block with a free spot right above it.
                        for (int y = yTop; y >= yBot; y--) {
                            BlockState st = level.getBlockStateAt(x, y, z);
                            if (st == null) continue;
                            String id = st.getIdentifier();
                            if ("minecraft:air".equals(id) || isLiquid(id)) continue;
                            BlockState above = level.getBlockStateAt(x, y + 1, z);
                            if (above != null && "minecraft:air".equals(above.getIdentifier())) {
                                es.plan(new Vec3(x, y + 1, z), layer);
                            }
                            break; // only the surface of this column
                        }
                    }
            },
            n -> p.sendMessage("§dFastEdit §7| snowed §f" + n + "§7 blocks."),
            t -> p.sendMessage("§c[FastEdit] " + describe(t)),
            session.undo());
        return true;
    }

    private static boolean isLiquid(String id) {
        return id.endsWith(":water") || id.endsWith(":lava");
    }
}
