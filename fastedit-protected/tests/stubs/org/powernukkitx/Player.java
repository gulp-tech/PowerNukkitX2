package org.powernukkitx;
import java.util.UUID;
import org.powernukkitx.level.Level;
/** Test-only stand-in, never package this with the plugin. */
public final class Player {
    private final UUID uuid;
    private Level level;
    public Player(UUID uuid, Level level) { this.uuid = uuid; this.level = level; }
    public UUID getUniqueId() { return uuid; }
    public Level getLevel() { return level; }
    public void setLevel(Level level) { this.level = level; }
}
