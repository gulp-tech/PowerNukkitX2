package fr.fastedit.command;

import fr.fastedit.block.Pattern;
import fr.fastedit.edit.EditEngine;
import fr.fastedit.math.Vec3;
import fr.fastedit.session.Session;
import fr.fastedit.shape.Flood;
import org.powernukkitx.Player;
import org.powernukkitx.block.Block;
import org.powernukkitx.block.BlockAir;

/** {@code //fill <pattern> <radius>} — fill connected air around the player. */
public class FillCommand extends FeCommand {
    public FillCommand() {
        super("fill", "Fill connected air near the player.");
        params(block("pattern", false), num("radius", false));
    }

    @Override
    protected boolean run(Player p, Session session, String[] args) {
        require(args.length >= 2, "usage: //fill <pattern> <radius>");
        Pattern pattern = Pattern.parse(args[0]);
        int radius = ExpandCommand.parseInt(args[1], "radius");
        require(radius >= 1, "radius must be >= 1");
        require(radius <= 128, "radius must be <= 128");

        var cells = Flood.fill(p.getLevel(), new Vec3(p.getFloorX(), p.getFloorY(), p.getFloorZ()), radius, block -> block instanceof BlockAir);
        if (cells.isEmpty()) {
            p.sendMessage("§dFastEdit §7| no connected air to fill.");
            return true;
        }
        EditEngine.get().submit(p.getUniqueId(), p.getLevel(),
            es -> cells.forEach(v -> es.plan(v, pattern)),
            n -> p.sendMessage("§dFastEdit §7| filled §f" + n + "§7 blocks."),
            t -> p.sendMessage("§c[FastEdit] " + describe(t)),
            session.undo());
        return true;
    }
}
