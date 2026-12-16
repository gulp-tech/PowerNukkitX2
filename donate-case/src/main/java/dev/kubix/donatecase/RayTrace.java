package dev.kubix.donatecase;

import org.powernukkitx.Player;
import org.powernukkitx.block.Block;
import org.powernukkitx.block.BlockAir;
import org.powernukkitx.level.Level;
import org.powernukkitx.level.Position;

/** Eye-ray block targeting for {@code /donatecase create} (PNX has no getTargetBlock). */
final class RayTrace {
    private RayTrace() {
    }

    /** First non-air block along the player's look direction, or {@code null}. */
    static Block targetBlock(Player player, double maxDistance) {
        if (player == null) return null;
        Level level = player.getLevel();
        if (level == null) return null;
        double yaw = Math.toRadians(player.getYaw());
        double pitch = Math.toRadians(player.getPitch());
        double dx = -Math.sin(yaw) * Math.cos(pitch);
        double dy = -Math.sin(pitch);
        double dz = Math.cos(yaw) * Math.cos(pitch);
        double ex = player.getX();
        double ey = player.getY() + player.getEyeHeight();
        double ez = player.getZ();
        for (double d = 0; d <= maxDistance; d += 0.2) {
            int bx = (int) Math.floor(ex + dx * d);
            int by = (int) Math.floor(ey + dy * d);
            int bz = (int) Math.floor(ez + dz * d);
            Block block = level.getBlock(new Position(bx, by, bz, level));
            if (!(block instanceof BlockAir)) return block;
        }
        return null;
    }
}
