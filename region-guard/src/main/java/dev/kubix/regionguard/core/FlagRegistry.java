package dev.kubix.regionguard.core;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** Registry of named flag types. Registration is safe across server and world threads. */
public final class FlagRegistry {
    public enum Type { STATE, TEXT }
    private final Map<String, Type> flags = new ConcurrentHashMap<>();
    public FlagRegistry() {
        for (String name : List.of("pvp", "build", "block-break", "block-place", "interact", "use", "chest-access",
                "mob-spawning", "mob-damage", "creeper-explosion", "tnt", "fire-spread", "lava-fire", "water-flow", "lava-flow",
                "invincible", "entry", "exit",
                // WorldGuard 7 parity: pickup/drop default to allow in the listeners (fallback = true).
                "item-pickup", "item-drop", "lighter", "vehicle-destroy", "other-explosion", "piston-move")) register(name, Type.STATE);
        register("greeting", Type.TEXT); register("farewell", Type.TEXT);
    }
    public void register(String name, Type type) {
        Objects.requireNonNull(name); Objects.requireNonNull(type);
        if (!name.matches("[a-z][a-z0-9-]{0,63}")) throw new IllegalArgumentException("invalid flag name");
        if (flags.putIfAbsent(name, type) != null) throw new IllegalArgumentException("flag already registered: " + name);
    }
    public Optional<Type> type(String name) { return Optional.ofNullable(flags.get(name)); }
    public Map<String, Type> snapshot() { return Map.copyOf(flags); }
}
