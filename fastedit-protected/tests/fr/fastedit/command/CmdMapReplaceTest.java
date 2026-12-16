package fr.fastedit.command;

import org.powernukkitx.Server;
import org.powernukkitx.command.Command;
import org.powernukkitx.command.SimpleCommandMap;
import org.powernukkitx.config.ServerSettings;
import org.powernukkitx.config.category.DebugSettings;

import java.lang.reflect.Field;
import java.nio.file.Files;
import java.util.HashMap;

/**
 * Proves the fill name-conflict fix: the core map boots with a vanilla /fill,
 * FastEdit's register() must replace it so //fill dispatches to FastEdit.
 * Mirrors the exact sequence used in FastEdit.register().
 *
 * SimpleCommandMap's constructor registers every core command, and a few of
 * them read Server.getInstance() during construction — so the test installs
 * an unsafe-allocated Server stand-in (no ctor, no network) first.
 */
public final class CmdMapReplaceTest {
    private static void check(boolean ok, String why) {
        if (!ok) throw new AssertionError(why);
    }

    private static void set(Object target, String field, Object value) throws Exception {
        Field f = target.getClass().getDeclaredField(field);
        f.setAccessible(true);
        f.set(target, value);
    }

    public static void main(String[] args) throws Exception {
        var unsafeField = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        unsafeField.setAccessible(true);
        sun.misc.Unsafe unsafe = (sun.misc.Unsafe) unsafeField.get(null);

        Server server = (Server) unsafe.allocateInstance(Server.class);
        set(server, "dataPath", Files.createTempDirectory("fe-cmdmap").toString() + "/");
        set(server, "levels", new HashMap<>());
        ServerSettings settings = (ServerSettings) unsafe.allocateInstance(ServerSettings.class);
        set(settings, "debugSettings", unsafe.allocateInstance(DebugSettings.class));
        set(server, "settings", settings);
        Field instance = Server.class.getDeclaredField("instance");
        instance.setAccessible(true);
        instance.set(null, server);

        SimpleCommandMap map = new SimpleCommandMap(server);
        Command vanilla = map.getCommand("fill");
        check(vanilla != null, "core map must contain vanilla fill at boot");

        // === mirror of FastEdit.register() ===
        Command ours = new Command("fill") {
        };
        Command prior = map.getCommand(ours.getName());
        if (prior != null && prior != ours) {
            map.unregister(ours.getName());
        }
        boolean registered = map.register("fastedit", ours);
        // === end mirror ===

        check(registered, "register() must succeed after replacing the core command");
        check(map.getCommand("fill") == ours, "fill must dispatch to FastEdit's command");
        check(map.getCommand("fastedit:fill") == ours, "prefixed fallback must also resolve");

        // A free name must not be touched by the replace branch.
        Command other = new Command("totally-unique-cmd") {
        };
        check(map.getCommand(other.getName()) == null, "no prior command for a unique name");
        check(map.register("fastedit", other), "unique name registers normally");

        System.out.println("CmdMapReplaceTest passed");
    }
}
