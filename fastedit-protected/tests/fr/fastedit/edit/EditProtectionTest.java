package fr.fastedit.edit;

import fr.fastedit.math.Vec3;
import org.powernukkitx.level.Level;
import java.util.UUID;

public final class EditProtectionTest {
    private static void check(boolean result, String message) {
        if (!result) throw new AssertionError(message);
    }
    public static void main(String[] args) throws Exception {
        var hooks = new EditProtection();
        UUID actor = UUID.randomUUID();
        var world = new Level();
        var pos = new Vec3(-1, 40, 16);
        check(!hooks.mayEdit(actor, world, pos), "no hook must deny");
        var optional = hooks.register((who, level, p) -> true);
        check(!hooks.mayEdit(actor, world, pos), "optional hook cannot replace required guard");
        var a = hooks.registerRequired((who, level, p) -> who.equals(actor) && p.equals(pos));
        try { hooks.registerRequired((who, level, p) -> true); throw new AssertionError("duplicate required guard"); }
        catch (IllegalStateException expected) { }
        check(hooks.mayEdit(actor, world, pos), "allow");
        check(!hooks.mayEdit(null, world, pos), "unknown actor");
        var b = hooks.register((who, level, p) -> false);
        check(!hooks.mayEdit(actor, world, pos), "deny overrides allow");
        b.close(); b.close();
        check(hooks.mayEdit(actor, world, pos), "unregister one guard");
        var c = hooks.register((who, level, p) -> { throw new IllegalStateException(); });
        check(!hooks.mayEdit(actor, world, pos), "guard failure denies");
        c.close(); a.close();
        check(!hooks.mayEdit(actor, world, pos), "closing required guard denies even with an optional allow");
        a.close();
        var replacement = hooks.registerRequired((who, level, p) -> true);
        check(hooks.mayEdit(actor, world, pos), "required guard can be re-registered");
        replacement.close(); optional.close();
        System.out.println("EditProtection tests passed");
    }
}
