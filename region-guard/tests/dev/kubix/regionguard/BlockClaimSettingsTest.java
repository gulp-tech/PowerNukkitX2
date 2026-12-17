package dev.kubix.regionguard;
import org.powernukkitx.utils.Config;
import java.io.File;

public class BlockClaimSettingsTest {
    public static void main(String[] args) {
        var config = new Config(new File(args[0]));
        var s = new BlockClaimSettings(config);
        if (s.byBlock.size() != 4 || s.byBlock.get("minecraft:iron_block").radius() != 5
            || s.byBlock.get("minecraft:gold_block").radius() != 8
            || s.byBlock.get("minecraft:diamond_block").durability() != 1
            || s.byBlock.get("minecraft:netherite_block").durability() != 3
            || s.recoveryMillis != 3600000) throw new AssertionError("default settings");
        config.set("blocks.emerald.block", "minecraft:emerald_block");
        config.set("blocks.emerald.radius", 7);
        config.set("blocks.emerald.durability", 2);
        var extended = new BlockClaimSettings(config);
        if (extended.byBlock.get("minecraft:emerald_block").radius() != 7 || extended.byBlock.size() != 5)
            throw new AssertionError("custom block type");
        config.set("blocks.duplicate.block", "minecraft:emerald_block");
        config.set("blocks.duplicate.radius", 1);
        config.set("blocks.duplicate.durability", 0);
        try { new BlockClaimSettings(config); throw new AssertionError("duplicate block accepted"); }
        catch (IllegalArgumentException expected) { }
        config.remove("blocks.duplicate");
        config.set("hologram-distance", 0);
        try { new BlockClaimSettings(config); throw new AssertionError("invalid distance accepted"); }
        catch (IllegalArgumentException expected) { }
        System.out.println("BlockClaimSettings tests passed");
    }
}
