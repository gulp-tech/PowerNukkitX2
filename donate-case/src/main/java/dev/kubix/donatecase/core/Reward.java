package dev.kubix.donatecase.core;

/**
 * One reward of a case. Pure data — no PNX classes, so tests run headless.
 * Two kinds: {@code item} (give an item) and {@code command} (run a console
 * command, e.g. a LuckPerms group add — placeholders {@code %player%} and
 * {@code {player}} are replaced with the opener's name).
 */
public final class Reward {
    /** Reward kind: {@code item} or {@code command}. */
    public String type = "item";
    /** Namespaced block/item id, e.g. {@code minecraft:diamond}. Item rewards. */
    public String id = "";
    public int meta;
    public int count = 1;
    /** Optional custom display name; empty string = none. Item rewards. */
    public String name = "";
    /** Relative weight; chances are weight / totalWeight. Values &lt;= 0 count as 1. */
    public int weight = 1;
    /** Console command line for {@code type=command} rewards. */
    public String command = "";

    public Reward() {
    }

    public Reward(String id, int meta, int count, String name, int weight) {
        this.id = id;
        this.meta = meta;
        this.count = count;
        this.name = name == null ? "" : name;
        this.weight = weight;
    }

    public static Reward command(String command, int weight) {
        Reward reward = new Reward();
        reward.type = "command";
        reward.command = command == null ? "" : command;
        reward.weight = weight;
        return reward;
    }

    public boolean isCommand() {
        return "command".equals(type);
    }

    public int effectiveWeight() {
        return weight <= 0 ? 1 : weight;
    }

    /** Human-readable description used in messages and history. */
    public String describe() {
        if (isCommand()) {
            // Custom display name (e.g. "Властелин") hides the raw command in chat.
            if (name != null && !name.isEmpty()) return name;
            return "cmd: " + command;
        }
        String base = (name == null || name.isEmpty()) ? id : name;
        return base + " x" + Math.max(1, count);
    }
}
