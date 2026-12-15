package fr.fastedit.command;

import fr.fastedit.block.Blocks;
import fr.fastedit.block.Pattern;
import fr.fastedit.edit.EditEngine;
import fr.fastedit.session.Session;
import org.powernukkitx.Player;
import org.powernukkitx.block.Block;
import org.powernukkitx.block.BlockFlowingWater;
import org.powernukkitx.level.Level;
import org.powernukkitx.level.Position;

/** {@code //fixwater <radius>} — turn flowing water back into still water. */
public class FixWaterCommand extends FeCommand {
    public FixWaterCommand() {
        super("fixwater", "Turn flowing water into still water.");
        params(num("radius", false));
    }

    @Override
    protected boolean run(Player p, Session session, String[] args) {
        require(args.length >= 1, "usage: //fixwater <radius>");
        int radius = ExpandCommand.parseInt(args[0], "radius");
        require(radius >= 1, "radius must be >= 1");
        require(radius <= 128, "radius must be <= 128");

        Level level = p.getLevel();
        require(level != null, "no world");
        var cells = new java.util.ArrayList<fr.fastedit.math.Vec3>();
        forEachInRadius(p, radius, pos -> {
            Block block = level.getBlock(pos);
            if (block instanceof BlockFlowingWater) cells.add(new fr.fastedit.math.Vec3(pos.getFloorX(), pos.getFloorY(), pos.getFloorZ()));
        });
        if (cells.isEmpty()) {
            p.sendMessage("§dFastEdit §7| no flowing water found.");
            return true;
        }
        Pattern still = Pattern.single(Blocks.water());
        EditEngine.get().submit(p.getUniqueId(), level,
            es -> cells.forEach(v -> es.plan(v, still)),
            n -> p.sendMessage("§dFastEdit §7| fixed §f" + n + "§7 blocks of water."),
            t -> p.sendMessage("§c[FastEdit] " + describe(t)),
            session.undo());
        return true;
    }

    static void forEachInRadius(Player p, int radius, java.util.function.Consumer<Position> visitor) {
        Level level = p.getLevel();
        if (level == null) return;
        int minX = p.getFloorX() - radius, minY = Math.max(level.getMinHeight(), p.getFloorY() - radius), minZ = p.getFloorZ() - radius;
        int maxX = p.getFloorX() + radius, maxY = Math.min(level.getMaxHeight() - 1, p.getFloorY() + radius), maxZ = p.getFloorZ() + radius;
        for (int x = minX; x <= maxX; x++)
            for (int y = minY; y <= maxY; y++)
                for (int z = minZ; z <= maxZ; z++)
                    visitor.accept(new Position(x, y, z, level));
    }
}
