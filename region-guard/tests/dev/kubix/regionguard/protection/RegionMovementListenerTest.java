package dev.kubix.regionguard.protection;

import dev.kubix.regionguard.api.event.RegionEnterEvent;
import dev.kubix.regionguard.api.event.RegionLeaveEvent;
import dev.kubix.regionguard.core.*;
import org.powernukkitx.Player;
import org.powernukkitx.event.Event;
import org.powernukkitx.event.player.PlayerJoinEvent;
import org.powernukkitx.event.player.PlayerMoveEvent;
import org.powernukkitx.event.player.PlayerTeleportEvent;
import org.powernukkitx.level.Level;
import org.powernukkitx.level.Location;
import org.powernukkitx.level.format.LevelProviderFactory;
import java.util.*;

public class RegionMovementListenerTest {
    static boolean bypass, cancelEnter;
    static Level joinLevel;
    static final List<Event> events=new ArrayList<>();
    static final List<String> messages=new ArrayList<>();
    public static class TestPlayer extends Player {
        public TestPlayer() { super(null,null); }
        @Override public boolean hasPermission(String permission) { return bypass; }
        @Override public String getName() { return "Alex"; }
        @Override public void sendMessage(String text) { messages.add(text); }
        @Override public Level getLevel() { return joinLevel; }
        @Override public int getFloorX() { return 1; }
        @Override public int getFloorY() { return 10; }
        @Override public int getFloorZ() { return 1; }
    }
    public static class TestLevel extends Level {
        public TestLevel() { super(null,"","",0,(LevelProviderFactory)null,null); }
        @Override public String getFolderName() { return "world"; }
    }
    public static class OtherLevel extends TestLevel { @Override public String getFolderName() { return "other"; } }
    static void check(boolean value,String message) { if (!value) throw new AssertionError(message); }
    static Region flags(Region r,Map<String,FlagValue> states,Map<String,String> texts) {
        return r.copy(r.minX(),r.minY(),r.minZ(),r.maxX(),r.maxY(),r.maxZ(),r.priority(),r.parent(),r.owners(),r.members(),states,texts);
    }
    public static void main(String[] args) throws Exception {
        var field=sun.misc.Unsafe.class.getDeclaredField("theUnsafe"); field.setAccessible(true); var unsafe=(sun.misc.Unsafe)field.get(null);
        var level=(Level)unsafe.allocateInstance(TestLevel.class); var other=(Level)unsafe.allocateInstance(OtherLevel.class);
        var player=(Player)unsafe.allocateInstance(TestPlayer.class);
        var manager=new ChunkRegionManager(); var r=Region.cuboid("world","r",0,0,0,5,20,5);
        manager.put(flags(r,Map.of("entry",FlagValue.DENY,"exit",FlagValue.DENY),Map.of("greeting","Hello {player} in {region}","farewell","Bye {region}")));
        var listener=new RegionMovementListener(manager,new RegionPolicy(manager),e -> {
            events.add(e); if (cancelEnter && e instanceof RegionEnterEvent enter) enter.setCancelled();
        },null);
        var outside=new Location(-1,10,1,level); var inside=new Location(1,10,1,level);
        var move=new PlayerMoveEvent(player,outside,inside); listener.onMove(move); check(move.isCancelled(),"entry deny"); check(events.isEmpty(),"denied flag should not fire API event");
        move=new PlayerMoveEvent(player,inside,outside); listener.onMove(move); check(move.isCancelled(),"exit deny");
        var sameBlock=new PlayerMoveEvent(player,inside,new Location(1.5,10,1,level)); listener.onMove(sameBlock); check(!sameBlock.isCancelled(),"same block");
        bypass=true; move=new PlayerMoveEvent(player,outside,inside); listener.onMove(move); check(!move.isCancelled() && events.size()==1 && events.get(0) instanceof RegionEnterEvent,"bypass and enter event");
        listener.afterMove(move); check(messages.equals(List.of("Hello Alex in r")),"greeting");
        events.clear(); messages.clear(); cancelEnter=true;
        move=new PlayerMoveEvent(player,outside,inside); listener.onMove(move); check(move.isCancelled(),"API cancel even with bypass");
        cancelEnter=false; bypass=false; events.clear();
        manager.put(flags(r,Map.of(),Map.of("farewell","Bye {region}")));
        var teleport=new PlayerTeleportEvent(player,inside,new Location(1,10,1,other),PlayerTeleportEvent.TeleportCause.PLUGIN);
        listener.onTeleport(teleport); check(!teleport.isCancelled() && events.size()==1 && events.get(0) instanceof RegionLeaveEvent,"cross-world leave");
        listener.afterTeleport(teleport); check(messages.equals(List.of("Bye r")),"farewell");
        move=new PlayerMoveEvent(player,outside,new Location(Double.NaN,10,1,level)); listener.onMove(move); check(move.isCancelled(),"non-finite location");
        // login while already inside: greeting without a boundary crossing, %player% alias
        events.clear(); messages.clear();
        manager.put(flags(r,Map.of(),Map.of("greeting","Welcome %player%, you are in {region}")));
        joinLevel=level;
        listener.onJoin(new PlayerJoinEvent(player,""));
        check(messages.equals(List.of("Welcome Alex, you are in r")),"join greeting with %player%");
        // tolerant placeholders: case-insensitivity and Cyrillic lookalike letters
        check(RegionMovementListener.applyPlaceholders("Hi %PLAYER%!", "Alex", "r").equals("Hi Alex!"),"case-insensitive %player%");
        check(RegionMovementListener.applyPlaceholders("Привет, {рlayer}!", "Alex", "r").equals("Привет, Alex!"),"cyrillic р in {рlayer}");
        check(RegionMovementListener.applyPlaceholders("{region}: {player}", "Alex", "spawn").equals("spawn: Alex"),"exact placeholders still work");
        check(RegionMovementListener.applyPlaceholders("{x} {unknown}", "Alex", "r").equals("{x} {unknown}"),"foreign tokens untouched");
        System.out.println("RegionMovementListener tests passed");
    }
}
