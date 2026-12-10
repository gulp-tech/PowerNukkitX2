package ru.kubixmc.kubixmenu;

import java.lang.ref.WeakReference;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import org.cloudburstmc.math.vector.Vector3i;
import org.cloudburstmc.protocol.bedrock.packet.UpdateBlockPacket;
import org.powernukkitx.Player;
import org.powernukkitx.level.Level;
import org.powernukkitx.math.Vector3;

/** Prevent an old window's delayed cleanup from erasing a newer fake chest. */
final class FakeChestOwnership {
    private record Owner(WeakReference<Object> token, WeakReference<Level> level) { }
    private static final Map<Player, Map<Vector3i, Owner>> OWNERS = new WeakHashMap<>();
    private static final ThreadLocal<Player> SPAWNING_SINGLE = new ThreadLocal<>();
    static void beginSingle(Player player) { SPAWNING_SINGLE.set(player); }
    static void endSingle() { SPAWNING_SINGLE.remove(); }
    static boolean spawningSingle(Player player) { return SPAWNING_SINGLE.get() == player; }
    static synchronized void claim(Player player, Object token, Set<Vector3> positions) {
        var map = OWNERS.computeIfAbsent(player, ignored -> new HashMap<>());
        for (Vector3 pos : positions) map.put(key(pos), new Owner(new WeakReference<>(token), new WeakReference<>(player.getLevel())));
    }
    static synchronized boolean tracks(Player player, Vector3i position) {
        Map<Vector3i, Owner> map = OWNERS.get(player);
        return map != null && map.containsKey(position);
    }
    static synchronized void restore(Player player, Object token, Set<Vector3> positions) {
        var map = OWNERS.get(player);
        if (map == null) return;
        var restore = new HashSet<Vector3>();
        var ownedKeys = new HashSet<Vector3i>();
        for (Vector3 pos : positions) {
            Vector3i key = key(pos);
            Owner owner = map.get(key);
            if (owner != null && owner.token().get() == token) {
                ownedKeys.add(key);
                // Never send block states from the wrong dimension after a teleport.
                if (owner.level().get() == player.getLevel()) restore.add(player.getLevel().getBlock(pos));
            }
        }
        player.getServer().getLogger().info("[KubixMENU trace] restore player=" + player.getName()
                + " positions=" + positions + " restored=" + restore);
        try {
            if (!restore.isEmpty()) player.getLevel().sendBlocks(new Player[]{player},
                    restore.toArray(Vector3[]::new), Set.of(UpdateBlockPacket.Flag.NETWORK), 0);
        } finally {
            for (Vector3i key : ownedKeys) {
                Owner owner = map.get(key);
                if (owner != null && owner.token().get() == token) map.remove(key);
            }
            if (map.isEmpty()) OWNERS.remove(player);
        }
    }
    private static Vector3i key(Vector3 pos) {
        return Vector3i.from(pos.getFloorX(), pos.getFloorY(), pos.getFloorZ());
    }
}
