package fr.fastedit.edit;

import fr.fastedit.math.Vec3;
import org.powernukkitx.level.Level;
import java.util.UUID;

/** Called synchronously on the server thread immediately before a block write. */
@FunctionalInterface
public interface EditGuard {
    boolean mayEdit(UUID actor, Level level, Vec3 position);
}
