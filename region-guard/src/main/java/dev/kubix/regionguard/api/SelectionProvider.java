package dev.kubix.regionguard.api;

import org.powernukkitx.Player;
import java.util.Optional;

/** Optional provider of inclusive cuboid selections. Invoke from the server thread. */
public interface SelectionProvider {
    Optional<Selection> selection(Player player);

    record Selection(String world, int x1, int y1, int z1, int x2, int y2, int z2) {
        public Selection {
            if (world == null || world.isBlank()) throw new IllegalArgumentException("missing world");
        }
    }
}
