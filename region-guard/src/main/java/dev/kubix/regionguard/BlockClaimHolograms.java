package dev.kubix.regionguard;

import dev.kubix.regionguard.core.BlockClaim;
import dev.kubix.regionguard.core.Region;
import dev.kubix.regionguard.core.RegionManager;
import org.powernukkitx.Player;
import org.powernukkitx.Server;
import org.powernukkitx.level.particle.FloatingTextParticle;
import org.powernukkitx.math.Vector3;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Per-player holograms; no entity is sent to viewers outside the configured distance. */
final class BlockClaimHolograms {
    private record Seen(FloatingTextParticle particle, String text) {}
    private final RegionManager regions;
    private final BlockClaimSettings settings;
    private final Map<UUID, Map<String, Seen>> viewers = new HashMap<>();

    BlockClaimHolograms(RegionManager regions, BlockClaimSettings settings) {
        this.regions = regions;
        this.settings = settings;
    }

    void tick() {
        long now = System.currentTimeMillis();
        var snapshot = regions.snapshot();
        Set<UUID> online = new HashSet<>();
        for (Player player : Server.getInstance().getOnlinePlayers().values()) {
            online.add(player.getUniqueId());
            var seen = viewers.computeIfAbsent(player.getUniqueId(), k -> new HashMap<>());
            Set<String> wanted = new HashSet<>();
            for (Region region : snapshot) {
                if (!region.world().equals(player.getLevel().getFolderName()) || !region.textFlags().containsKey("blockclaim.version")) continue;
                BlockClaim claim;
                try { claim = BlockClaim.fromRegion(region).recover(now, settings.recoveryMillis); }
                catch (IllegalArgumentException ex) { continue; }
                double dx = player.x - (claim.x() + .5), dy = player.y - (claim.y() + 1.5), dz = player.z - (claim.z() + .5);
                if (dx * dx + dy * dy + dz * dz > (double) settings.hologramDistance * settings.hologramDistance) continue;
                String key = claim.world() + ":" + claim.id();
                wanted.add(key);
                String text = settings.hologramTitle.replace("{radius}", Integer.toString(claim.radius()));
                if (claim.maxDurability() > 0) text += "\n" + settings.hologramDurability
                        .replace("{current}", Integer.toString(claim.durability())).replace("{max}", Integer.toString(claim.maxDurability()));
                text = text.replace('&', '§');
                Seen old = seen.get(key);
                if (old != null && old.text().equals(text)) continue;
                if (old != null) hide(player, old.particle());
                FloatingTextParticle particle = new FloatingTextParticle(new Vector3(claim.x() + .5, claim.y() + 1.6, claim.z() + .5), text);
                send(player, particle);
                seen.put(key, new Seen(particle, text));
            }
            for (String key : new HashSet<>(seen.keySet())) if (!wanted.contains(key)) {
                hide(player, seen.remove(key).particle());
            }
        }
        viewers.keySet().retainAll(online);
    }

    void close() {
        for (Player player : Server.getInstance().getOnlinePlayers().values()) {
            var seen = viewers.get(player.getUniqueId());
            if (seen != null) for (Seen value : seen.values()) hide(player, value.particle());
        }
        viewers.clear();
    }
    private static void hide(Player player, FloatingTextParticle particle) {
        particle.setInvisible();
        send(player, particle);
    }
    private static void send(Player player, FloatingTextParticle particle) {
        for (var packet : particle.encode()) Server.broadcastPacket(new Player[]{player}, packet);
    }
}
