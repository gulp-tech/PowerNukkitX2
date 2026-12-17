package dev.kubix.regionguard;

import org.powernukkitx.utils.Config;
import org.powernukkitx.utils.ConfigSection;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/** Strictly validated block-claim settings. */
final class BlockClaimSettings {
    record Type(String name, String block, int radius, int durability) {}
    final boolean enabled;
    final long recoveryMillis;
    final int hologramDistance;
    final int blastDistance;
    final String hologramTitle;
    final String hologramDurability;
    final Map<String, Type> byBlock;

    static BlockClaimSettings disabled() { return new BlockClaimSettings(); }
    private BlockClaimSettings() {
        enabled = false; recoveryMillis = 3_600_000; hologramDistance = 12; blastDistance = 4;
        hologramTitle = ""; hologramDurability = ""; byBlock = Map.of();
    }

    BlockClaimSettings(Config config) {
        Objects.requireNonNull(config);
        enabled = config.getBoolean("enabled", true);
        long seconds = config.getInt("recovery-seconds", 3600);
        if (seconds < 1 || seconds > 31_536_000) throw new IllegalArgumentException("recovery-seconds must be 1..31536000");
        recoveryMillis = Math.multiplyExact(seconds, 1000L);
        blastDistance = config.getInt("blast-distance", 4);
        if (blastDistance < 1 || blastDistance > 32) throw new IllegalArgumentException("blast-distance must be 1..32");
        hologramDistance = config.getInt("hologram-distance", 12);
        if (hologramDistance < 1 || hologramDistance > 128) throw new IllegalArgumentException("hologram-distance must be 1..128");
        hologramTitle = config.getString("hologram-title", "&bПриват &7· &f{radius} блоков");
        hologramDurability = config.getString("hologram-durability", "&7Прочность: &f{current}/{max}");
        ConfigSection sections = config.getSection("blocks");
        Map<String, Type> parsed = new LinkedHashMap<>();
        for (String key : sections.keySet()) {
            if (!key.matches("[a-z0-9_-]{1,64}")) throw new IllegalArgumentException("invalid block claim type: " + key);
            Object raw = sections.get(key);
            if (!(raw instanceof Map<?, ?>)) throw new IllegalArgumentException("invalid block claim section: " + key);
            ConfigSection entry = sections.getSection(key);
            String block = entry.getString("block", "").toLowerCase(Locale.ROOT);
            if (!block.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")) throw new IllegalArgumentException("invalid block id for " + key);
            int radius = entry.getInt("radius", -1), durability = entry.getInt("durability", -1);
            if (radius < 0 || radius > 10000 || durability < 0 || durability > 1000000)
                throw new IllegalArgumentException("invalid radius or durability for " + key);
            if (parsed.putIfAbsent(block, new Type(key, block, radius, durability)) != null)
                throw new IllegalArgumentException("duplicate block id: " + block);
        }
        if (enabled && parsed.isEmpty()) throw new IllegalArgumentException("no block claim types configured");
        byBlock = Map.copyOf(parsed);
    }
}
