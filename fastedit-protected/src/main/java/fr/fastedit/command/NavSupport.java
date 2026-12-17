package fr.fastedit.command;

import org.powernukkitx.Player;
import org.powernukkitx.level.Level;
import org.powernukkitx.level.Location;
import org.powernukkitx.math.Vector3;
import org.powernukkitx.event.player.PlayerTeleportEvent.TeleportCause;

/**
 * Shared helpers for the WorldEdit-style navigation commands
 * (//jumpto, //thru, //up, //ceil, //ascend, //descend, //unstuck).
 *
 * <p>Nukkit {@link Vector3} math is mutating ({@code add}/{@code multiply}
 * change the receiver), so every step builds a fresh instance here.
 */
final class NavSupport {

    private NavSupport() {}

    /** Precise look direction as a unit vector (same axes as {@link ExpandCommand#lookStep}). */
    static Vector3 lookVec(Player p) {
        double yaw = Math.toRadians(p.getYaw());
        double pitch = Math.toRadians(p.getPitch());
        double dx = -Math.sin(yaw) * Math.cos(pitch);
        double dy = -Math.sin(pitch);
        double dz =  Math.cos(yaw) * Math.cos(pitch);
        return new Vector3(dx, dy, dz);
    }

    /** New vector {@code from + dir * t} (no mutation of the inputs). */
    static Vector3 step(Vector3 from, Vector3 dir, double t) {
        return new Vector3(from.x + dir.x * t, from.y + dir.y * t, from.z + dir.z * t);
    }

    /** Eye position of the player. */
    static Vector3 eye(Player p) {
        return new Vector3(p.getX(), p.getY() + p.getEyeHeight(), p.getZ());
    }

    /**
     * True when a player-sized column (feet + head) at this block position
     * contains no blocking block: raycasts ignore air, liquids and passable
     * blocks, so tall grass or torches do not count as obstruction.
     */
    static boolean freeColumn(Level level, int x, int y, int z) {
        if (y < level.getMinHeight() || y + 1 >= level.getMaxHeight()) return false;
        Vector3 feet  = new Vector3(x + 0.5, y + 0.1, z + 0.5);
        Vector3 head  = new Vector3(x + 0.5, y + 1.9, z + 0.5);
        return level.raycastBlocks(feet, head, true, false, 0.5, false, false, true).isEmpty();
    }

    /** First blocking block straight up from the eye, or null within {@code maxBlocks}. */
    static org.powernukkitx.block.Block ceilingAbove(Level level, Vector3 eye, double maxBlocks) {
        var hits = level.raycastBlocks(eye, new Vector3(eye.x, eye.y + maxBlocks, eye.z),
            true, false, 0.5, false, false, true);
        return hits.isEmpty() ? null : hits.get(0);
    }

    /** Teleport keeping the current look direction. */
    static void tp(Player p, double x, double y, double z) {
        p.teleport(new Location(x, y, z, p.getYaw(), p.getPitch(), p.getLevel()),
            TeleportCause.PLUGIN);
    }
}
