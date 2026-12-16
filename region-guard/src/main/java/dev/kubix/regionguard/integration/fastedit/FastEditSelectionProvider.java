package dev.kubix.regionguard.integration.fastedit;

import dev.kubix.regionguard.api.SelectionProvider;
import fr.fastedit.session.SessionManager;
import org.powernukkitx.Player;
import java.util.Optional;

/** Adapter for FastEdit 1.3.2. Only enable this class when FastEdit is installed. */
public final class FastEditSelectionProvider implements SelectionProvider {
    @Override public Optional<Selection> selection(Player player) {
        if (player == null) return Optional.empty();
        var session = SessionManager.get().ofOrNull(player.getUniqueId());
        if (session == null || !session.hasSelection() || session.level() == null
                || session.level() != player.getLevel()) return Optional.empty();
        var p1 = session.pos1();
        var p2 = session.pos2();
        if (p1 == null || p2 == null) return Optional.empty();
        return Optional.of(new Selection(session.level().getFolderName(),
                p1.x(), p1.y(), p1.z(), p2.x(), p2.y(), p2.z()));
    }
}
