package fr.fastedit.command;

import fr.fastedit.block.Blocks;
import fr.fastedit.block.Pattern;
import fr.fastedit.edit.EditEngine;
import fr.fastedit.session.Session;
import org.powernukkitx.Player;
import org.powernukkitx.block.Block;
import org.powernukkitx.block.BlockFire;

/** {@code //ex <radius>} — remove fire around the player (WorldEdit's //ex). */
public class ExCommand extends FeCommand {
    public ExCommand() {
        super("ex", "Extinguish fire near the player.");
        params(num("radius", false));
    }

    @Override
    protected boolean run(Player p, Session session, String[] args) {
        require(args.length >= 1, "usage: //ex <radius>");
        int radius = ExpandCommand.parseInt(args[0], "radius");
        require(radius >= 1, "radius must be >= 1");
        require(radius <= 128, "radius must be <= 128");

        var cells = new java.util.ArrayList<fr.fastedit.math.Vec3>();
        var level = p.getLevel();
        require(level != null, "no world");
        FixWaterCommand.forEachInRadius(p, radius, pos -> {
            Block block = level.getBlock(pos);
            if (block instanceof BlockFire) cells.add(new fr.fastedit.math.Vec3(pos.getFloorX(), pos.getFloorY(), pos.getFloorZ()));
        });
        if (cells.isEmpty()) {
            p.sendMessage("§dFastEdit §7| no fire found.");
            return true;
        }
        Pattern air = Pattern.single(Blocks.air());
        EditEngine.get().submit(p.getUniqueId(), level,
            es -> cells.forEach(v -> es.plan(v, air)),
            n -> p.sendMessage("§dFastEdit §7| extinguished §f" + n + "§7 blocks of fire."),
            t -> p.sendMessage("§c[FastEdit] " + describe(t)),
            session.undo());
        return true;
    }
}
