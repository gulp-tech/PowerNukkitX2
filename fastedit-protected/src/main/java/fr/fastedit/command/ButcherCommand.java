package fr.fastedit.command;

import fr.fastedit.session.Session;
import org.powernukkitx.Player;
import org.powernukkitx.entity.Entity;
import org.powernukkitx.entity.EntityLiving;

/** {@code //butcher <radius>} — kill living entities around the player (WorldEdit's //butcher). */
public class ButcherCommand extends FeCommand {
    public ButcherCommand() {
        super("butcher", "Kill living entities near the player.");
        params(num("radius", false));
    }

    @Override
    protected boolean run(Player p, Session session, String[] args) {
        require(args.length >= 1, "usage: //butcher <radius>");
        int radius = ExpandCommand.parseInt(args[0], "radius");
        require(radius >= 1, "radius must be >= 1");
        require(radius <= 128, "radius must be <= 128");

        int killed = 0;
        for (Entity entity : p.getLevel().getEntities(p, radius, false)) {
            if (entity instanceof EntityLiving && !(entity instanceof Player) && entity.isAlive()) {
                entity.kill();
                killed++;
            }
        }
        p.sendMessage("§dFastEdit §7| butchered §f" + killed + "§7 entities.");
        return true;
    }
}
