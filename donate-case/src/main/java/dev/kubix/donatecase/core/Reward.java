package dev.kubix.donatecase.core;

/** One reward of a case. Pure data — no PNX classes, so tests run headless. */
public final class Reward {
    /** Reward kind. Only {@code item} is implemented in v1. */
    public String type = "item";
    /** Namespaced block/item id, e.g. {@code minecraft:diamond}. */
    public String id;
    public int meta;
    public int count = 1;
    /** Optional custom display name; empty string = none. */
    public String name = "";
    /** Relative weight; chances are weight / totalWeight. Values &lt;= 0 count as 1. */
    public int weight = 1;

    public Reward() {
    }

    public Reward(String id, int meta, int count, String name, int weight) {
        this.id = id;
        this.meta = meta;
        this.count = count;
        this.name = name == null ? "" : name;
        this.weight = weight;
    }

    public int effectiveWeight() {
        return weight <= 0 ? 1 : weight;
    }

    /** Human-readable description used in messages and history. */
    public String describe() {
        String base = (name == null || name.isEmpty()) ? id : name;
        return base + " x" + Math.max(1, count);
    }
}
