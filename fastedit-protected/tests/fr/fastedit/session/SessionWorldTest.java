package fr.fastedit.session;

import fr.fastedit.math.Vec3;
import org.powernukkitx.level.Level;
import java.util.UUID;

public final class SessionWorldTest {
    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
    public static void main(String[] args) {
        var session = new Session(UUID.randomUUID());
        var first = new Level(); var second = new Level();
        session.setPos1(first, new Vec3(1, 2, 3));
        session.setPos2(first, new Vec3(4, 5, 6));
        check(session.hasSelection(), "same-world selection");
        session.setPos1(second, new Vec3(7, 8, 9));
        check(!session.hasSelection() && session.pos2() == null, "old world pos2 must be cleared");
        session.setPos2(second, new Vec3(10, 11, 12));
        check(session.hasSelection(), "new selection");
        session.setLevel(first);
        check(!session.hasSelection() && session.pos1() == null && session.pos2() == null, "setLevel clears both");
        System.out.println("SessionWorld tests passed");
    }
}
