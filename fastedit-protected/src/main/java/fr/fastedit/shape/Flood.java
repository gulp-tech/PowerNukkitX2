package fr.fastedit.shape;

import fr.fastedit.math.Vec3;
import org.powernukkitx.block.Block;
import org.powernukkitx.level.Level;
import org.powernukkitx.level.Position;

import java.util.ArrayDeque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.function.Predicate;

/**
 * Radius-limited six-connected flood fills used by {@code //drain} and
 * {@code //fill}: walk out from the start block through blocks the predicate
 * accepts, never leaving the {@code |d| <= radius} cube around the start, and
 * never growing past {@link #MAX_BLOCKS}.
 */
public final class Flood {
    private Flood() {}

    public static final int MAX_BLOCKS = 200_000;

    public static List<Vec3> fill(Level level, Vec3 start, int radius, Predicate<Block> accept) {
        if (radius < 1) throw new IllegalArgumentException("radius must be >= 1");
        Vec3 origin = new Vec3(start.x(), start.y(), start.z());
        LinkedHashSet<Vec3> out = new LinkedHashSet<>();
        if (!inCube(origin, origin, radius) || !accept.test(blockAt(level, origin))) return List.of();
        ArrayDeque<Vec3> queue = new ArrayDeque<>();
        out.add(origin);
        queue.add(origin);
        while (!queue.isEmpty() && out.size() < MAX_BLOCKS) {
            Vec3 c = queue.poll();
            for (Vec3 n : neighbours(c)) {
                if (out.contains(n) || !inCube(n, origin, radius)) continue;
                if (accept.test(blockAt(level, n))) {
                    out.add(n);
                    queue.add(n);
                }
            }
        }
        return List.copyOf(out);
    }

    private static Vec3[] neighbours(Vec3 c) {
        return new Vec3[]{
            new Vec3(c.x() + 1, c.y(), c.z()), new Vec3(c.x() - 1, c.y(), c.z()),
            new Vec3(c.x(), c.y() + 1, c.z()), new Vec3(c.x(), c.y() - 1, c.z()),
            new Vec3(c.x(), c.y(), c.z() + 1), new Vec3(c.x(), c.y(), c.z() - 1)};
    }

    private static boolean inCube(Vec3 p, Vec3 origin, int radius) {
        return Math.abs(p.x() - origin.x()) <= radius
            && Math.abs(p.y() - origin.y()) <= radius
            && Math.abs(p.z() - origin.z()) <= radius;
    }

    private static Block blockAt(Level level, Vec3 v) {
        return level.getBlock(new Position(v.x(), v.y(), v.z(), level));
    }
}
