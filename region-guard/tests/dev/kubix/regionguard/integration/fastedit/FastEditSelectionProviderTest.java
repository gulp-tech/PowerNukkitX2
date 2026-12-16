package dev.kubix.regionguard.integration.fastedit;

import fr.fastedit.math.Vec3;
import fr.fastedit.session.SessionManager;
import org.powernukkitx.Player;
import org.powernukkitx.level.Level;
import java.util.UUID;

public final class FastEditSelectionProviderTest {
    private static void check(boolean ok, String message) { if (!ok) throw new AssertionError(message); }
    public static void main(String[] args) {
        var provider = new FastEditSelectionProvider();
        var world = new Level("world");
        var player = new Player(UUID.randomUUID(), world);
        check(provider.selection(null).isEmpty(), "null player");
        check(provider.selection(player).isEmpty(), "missing session");
        var session = SessionManager.get().of(player);
        session.setPos1(world, new Vec3(-2, 3, 5));
        check(provider.selection(player).isEmpty(), "incomplete");
        session.setPos2(world, new Vec3(10, 60, -20));
        var selection = provider.selection(player).orElseThrow();
        check(selection.world().equals("world") && selection.x1() == -2 && selection.z2() == -20, "selection points");
        player.setLevel(new Level("other"));
        check(provider.selection(player).isEmpty(), "wrong world");
        session.setPos1(player.getLevel(), new Vec3(0, 0, 0));
        check(provider.selection(player).isEmpty(), "old world point cleared");
        System.out.println("FastEditSelectionProvider tests passed");
    }
}
