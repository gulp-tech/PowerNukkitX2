package fr.fastedit.command;

import fr.fastedit.block.Blocks;
import fr.fastedit.block.Pattern;
import fr.fastedit.edit.EditEngine;
import fr.fastedit.math.Vec3;
import fr.fastedit.session.Session;
import fr.fastedit.shape.Flood;
import org.powernukkitx.Player;
import org.powernukkitx.block.Block;
import org.powernukkitx.block.BlockFlowingLava;
import org.powernukkitx.block.BlockFlowingWater;
import org.powernukkitx.block.BlockLava;
import org.powernukkitx.block.BlockWater;

/** {@code //drain <radius>} — remove connected water and lava around the player. */
public class DrainCommand extends FeCommand {
    public DrainCommand() {
        super("drain", "Drain connected water and lava near the player.");
        params(num("radius", false));
    }

    @Override
    protected boolean run(Player p, Session session, String[] args) {
        require(args.length >= 1, "usage: //drain <radius>");
        int radius = ExpandCommand.parseInt(args[0], "radius");
        require(radius >= 1, "radius must be >= 1");
        require(radius <= 128, "radius must be <= 128");

        var cells = Flood.fill(p.getLevel(), new Vec3(p.getFloorX(), p.getFloorY(), p.getFloorZ()), radius, DrainCommand::isLiquid);
        if (cells.isEmpty()) {
            p.sendMessage("§dFastEdit §7| no connected liquid found.");
            return true;
        }
        Pattern air = Pattern.single(Blocks.air());
        EditEngine.get().submit(p.getUniqueId(), p.getLevel(),
            es -> cells.forEach(v -> es.plan(v, air)),
            n -> p.sendMessage("§dFastEdit §7| drained §f" + n + "§7 blocks."),
            t -> p.sendMessage("§c[FastEdit] " + describe(t)),
            session.undo());
        return true;
    }

    private static boolean isLiquid(Block block) {
        return block instanceof BlockWater || block instanceof BlockFlowingWater
            || block instanceof BlockLava || block instanceof BlockFlowingLava;
    }
}
