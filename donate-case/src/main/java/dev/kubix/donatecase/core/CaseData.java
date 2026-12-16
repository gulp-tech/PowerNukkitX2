package dev.kubix.donatecase.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** One placed case: a block position in a world plus its reward list. */
public final class CaseData {
    public String name;
    /** Optional pretty name shown in player-facing messages (Cyrillic ok), e.g. «донат». */
    public String display;
    public String world;
    public int x;
    public int y;
    public int z;
    /** Per-case animation style; {@code null} = use the config default. */
    public String animation;
    /**
     * Per-case hologram: {@code null} = global config text, {@code "off"} =
     * no hologram, anything else = custom text (placeholders {case} allowed).
     */
    public String hologram;
    public final List<Reward> rewards = new ArrayList<>();

    public CaseData() {
    }

    public CaseData(String name, String world, int x, int y, int z) {
        this.name = name;
        this.world = world;
        this.x = x;
        this.y = y;
        this.z = z;
    }

    /** Lookup key of the block the case sits on. */
    public String positionKey() {
        return world + ":" + x + ":" + y + ":" + z;
    }

    public static String positionKey(String world, int x, int y, int z) {
        return world + ":" + x + ":" + y + ":" + z;
    }

    /** Case names double as file names: keep them filesystem- and command-safe. */
    public static boolean isValidName(String name) {
        return name != null && name.matches("[a-z0-9_-]{1,32}");
    }

    public static String normalizeName(String name) {
        return name == null ? "" : name.toLowerCase(Locale.ROOT);
    }
}
