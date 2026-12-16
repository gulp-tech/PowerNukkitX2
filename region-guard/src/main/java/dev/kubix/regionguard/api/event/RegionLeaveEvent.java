package dev.kubix.regionguard.api.event;

import dev.kubix.regionguard.core.Region;
import org.powernukkitx.Player;
import org.powernukkitx.event.Cancellable;
import org.powernukkitx.event.Event;
import org.powernukkitx.event.HandlerList;
import java.util.Objects;

/** Emitted before an event-observed endpoint transition out of this region.
 * Cancellation rejects that movement or teleport, but does not cover PNX paths that emit no event. */
public final class RegionLeaveEvent extends Event implements Cancellable {
    private static final HandlerList HANDLERS = new HandlerList();
    private final Player player;
    private final Region region;
    public RegionLeaveEvent(Player player, Region region) {
        this.player = Objects.requireNonNull(player); this.region = Objects.requireNonNull(region);
    }
    public static HandlerList getHandlers() { return HANDLERS; }
    public Player getPlayer() { return player; }
    public Region getRegion() { return region; }
}
