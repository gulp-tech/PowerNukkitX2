package fr.fastedit.command;

import org.powernukkitx.Player;
import fr.fastedit.block.Blocks;
import fr.fastedit.block.Pattern;
import fr.fastedit.edit.EditEngine;
import fr.fastedit.session.Session;
import org.powernukkitx.block.BlockState;

/**
 * {@code //thaw [radius]} — melt snow layers and ice near the player
 * (snow → air, ice → water; packed/blue ice stays).
 */
public class ThawCommand extends FeCommand {
    public ThawCommand() { super("thaw", "Remove snow and melt ice near you.");
        params(num("radius", true));
    }

    @Override
    protected boolean run(Player p, Session session, String[] args) {
        int radius = args.length > 0 ? ExpandCommand.parseInt(args[0], "radius") : 10;
        require(radius >= 1, "radius must be >= 1");
        require(radius <= 64, "radius must be <= 64");

        Pattern air = Pattern.single(Blocks.air());
        Pattern water = Pattern.single(Blocks.state("minecraft:water") != null
            ? Blocks.state("minecraft:water") : Blocks.water());

        int cx = p.getFloorX(), cy = p.getFloorY(), cz = p.getFloorZ();
        int r2 = radius * radius;
        int minY = p.getLevel().getMinHeight(), maxY = p.getLevel().getMaxHeight() - 1;
        int yTop = Math.min(cy + 32, maxY);
        int yBot = Math.max(cy - 32, minY);

        EditEngine.get().submit(p.getUniqueId(), p.getLevel(),
            es -> {
                var level = es.level();
                for (int dx = -radius; dx <= radius; dx++)
                    for (int dy = yBot - cy; dy <= yTop - cy; dy++)
                        for (int dz = -radius; dz <= radius; dz++) {
                            if (dx * dx + dy * dy + dz * dz > r2) continue;
                            int x = cx + dx, y = cy + dy, z = cz + dz;
                            BlockState st = level.getBlockStateAt(x, y, z);
                            if (st == null) continue;
                            switch (st.getIdentifier()) {
                                case "minecraft:snow_layer", "minecraft:snow" ->
                                    es.plan(new fr.fastedit.math.Vec3(x, y, z), air);
                                case "minecraft:ice", "minecraft:frosted_ice" ->
                                    es.plan(new fr.fastedit.math.Vec3(x, y, z), water);
                                default -> { }
                            }
                        }
            },
            n -> p.sendMessage("§dFastEdit §7| thawed §f" + n + "§7 blocks."),
            t -> p.sendMessage("§c[FastEdit] " + describe(t)),
            session.undo());
        return true;
    }
}
