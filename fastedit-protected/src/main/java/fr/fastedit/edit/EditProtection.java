package fr.fastedit.edit;

import fr.fastedit.math.Vec3;
import org.powernukkitx.level.Level;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Experimental mandatory protection hook for this FastEdit fork.
 * A required region guard must be registered in addition to any optional guards.
 * Unknown actor, an absent required guard, or guard failure denies the edit.
 * Register and remove guards on the server thread; callbacks execute immediately
 * before a write on that thread.
 */
public final class EditProtection {
    private volatile Registration required;
    private volatile List<Registration> guards = List.of();

    /** Register the mandatory region-protection hook. At most one may be active. */
    public synchronized AutoCloseable registerRequired(EditGuard guard) {
        Objects.requireNonNull(guard, "guard");
        if (required != null) throw new IllegalStateException("a required edit guard is already registered");
        return required = new Registration(guard, true);
    }

    /** An additional restriction; this cannot replace the required region guard. */
    public synchronized AutoCloseable register(EditGuard guard) {
        var registration = new Registration(Objects.requireNonNull(guard, "guard"), false);
        var updated = new ArrayList<>(guards);
        updated.add(registration);
        guards = List.copyOf(updated);
        return registration;
    }

    public boolean mayEdit(UUID actor, Level level, Vec3 position) {
        Registration mandatory = required;
        List<Registration> snapshot = guards;
        if (actor == null || level == null || position == null || mandatory == null) return false;
        try {
            if (!mandatory.active || !mandatory.guard.mayEdit(actor, level, position)) return false;
            for (Registration registration : snapshot) {
                if (registration.active && !registration.guard.mayEdit(actor, level, position)) return false;
            }
            return mandatory.active && required == mandatory;
        } catch (RuntimeException | LinkageError error) {
            return false;
        }
    }

    private final class Registration implements AutoCloseable {
        private final EditGuard guard;
        private final boolean mandatory;
        private volatile boolean active = true;
        private Registration(EditGuard guard, boolean mandatory) { this.guard = guard; this.mandatory = mandatory; }
        @Override public void close() {
            synchronized (EditProtection.this) {
                active = false;
                if (mandatory) {
                    if (required == this) required = null;
                } else {
                    var updated = new ArrayList<>(guards);
                    updated.remove(this);
                    guards = List.copyOf(updated);
                }
            }
        }
    }
}
