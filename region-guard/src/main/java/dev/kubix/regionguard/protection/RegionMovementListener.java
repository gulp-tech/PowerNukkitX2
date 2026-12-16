package dev.kubix.regionguard.protection;

import dev.kubix.regionguard.api.event.RegionEnterEvent;
import dev.kubix.regionguard.api.event.RegionLeaveEvent;
import dev.kubix.regionguard.core.Region;
import dev.kubix.regionguard.core.RegionManager;
import dev.kubix.regionguard.core.RegionPolicy;
import org.powernukkitx.Player;
import org.powernukkitx.event.Event;
import org.powernukkitx.event.EventHandler;
import org.powernukkitx.event.EventPriority;
import org.powernukkitx.event.Listener;
import org.powernukkitx.event.player.PlayerJoinEvent;
import org.powernukkitx.event.player.PlayerMoveEvent;
import org.powernukkitx.event.player.PlayerTeleportEvent;
import org.powernukkitx.level.Location;
import org.powernukkitx.plugin.PluginLogger;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Endpoint-based experimental movement checks. Some PNX movement paths emit no event. */
public final class RegionMovementListener implements Listener {
    private final RegionManager regions;
    private final RegionPolicy policy;
    private final Consumer<Event> dispatch;
    private final PluginLogger logger;
    public RegionMovementListener(RegionManager regions, RegionPolicy policy, Consumer<Event> dispatch, PluginLogger logger) {
        this.regions = regions; this.policy = policy; this.dispatch = dispatch; this.logger = logger;
    }
    private record Key(String world, String id) {}
    private record Crossing(List<Region> leaving, List<Region> entering, boolean exitAllowed, boolean entryAllowed) {}
    private static Key key(Region r) { return new Key(r.world(),r.id()); }
    private static boolean valid(Location p) {
        return p != null && p.getLevel() != null && Double.isFinite(p.x) && Double.isFinite(p.y) && Double.isFinite(p.z)
                && p.x >= Integer.MIN_VALUE && p.x < (double)Integer.MAX_VALUE + 1
                && p.y >= Integer.MIN_VALUE && p.y < (double)Integer.MAX_VALUE + 1
                && p.z >= Integer.MIN_VALUE && p.z < (double)Integer.MAX_VALUE + 1;
    }
    private Crossing crossing(Location from, Location to) {
        if (!valid(from) || !valid(to)) return null;
        String fromWorld=from.getLevel().getFolderName(), toWorld=to.getLevel().getFolderName();
        if (fromWorld.equals(toWorld) && from.getFloorX()==to.getFloorX() && from.getFloorY()==to.getFloorY()
                && from.getFloorZ()==to.getFloorZ()) return new Crossing(List.of(),List.of(),true,true);
        synchronized (regions) {
            var oldRegions=regions.at(fromWorld,from.getFloorX(),from.getFloorY(),from.getFloorZ());
            var newRegions=regions.at(toWorld,to.getFloorX(),to.getFloorY(),to.getFloorZ());
            Set<Key> oldKeys=new HashSet<>(), newKeys=new HashSet<>();
            oldRegions.forEach(r -> oldKeys.add(key(r))); newRegions.forEach(r -> newKeys.add(key(r)));
            var leaving=new ArrayList<Region>(); var entering=new ArrayList<Region>();
            for (Region r:oldRegions) if (!newKeys.contains(key(r))) leaving.add(r);
            for (Region r:newRegions) if (!oldKeys.contains(key(r))) entering.add(r);
            boolean exit = leaving.isEmpty() || policy.permitsFlag(fromWorld,from.getFloorX(),from.getFloorY(),from.getFloorZ(),"exit",true);
            boolean entry = entering.isEmpty() || policy.permitsFlag(toWorld,to.getFloorX(),to.getFloorY(),to.getFloorZ(),"entry",true);
            return new Crossing(List.copyOf(leaving),List.copyOf(entering),exit,entry);
        }
    }
    private boolean permit(Player player, Location from, Location to) {
        if (player == null) return false;
        Crossing crossing=crossing(from,to);
        if (crossing == null) return false;
        if (!player.hasPermission("regionguard.bypass") && (!crossing.exitAllowed || !crossing.entryAllowed)) return false;
        for (Region region:crossing.leaving) {
            var event=new RegionLeaveEvent(player,region); dispatch.accept(event);
            if (event.isCancelled()) return false;
        }
        for (Region region:crossing.entering) {
            var event=new RegionEnterEvent(player,region); dispatch.accept(event);
            if (event.isCancelled()) return false;
        }
        return true;
    }
    private String inheritedText(Region region, String flag) {
        while (region != null) {
            String text=region.textFlags().get(flag);
            if (text != null) return text;
            region=region.parent() == null ? null : regions.get(region.world(),region.parent()).orElse(null);
        }
        return null;
    }
    private void message(Player player, List<Region> changed, String flag) {
        // 'at' sorts by descending priority and then id; first defined text wins.
        String text=null; Region winner=null;
        synchronized (regions) {
            for (Region region:changed) {
                text=inheritedText(region,flag);
                if (text != null) { winner=region; break; }
            }
        }
        if (text != null) {
            String sent = applyPlaceholders(text, player.getName(), winner.id());
            player.sendMessage(sent);
            // Console proof of what was actually sent (and which build is running).
            if (logger != null) logger.info(flag + " -> " + player.getName() + ": " + sent);
        }
    }
    private static final Pattern TOKEN = Pattern.compile("[{%]([^{}%]{1,16})[%}]");
    /**
     * Greeting/farewell placeholders: {@code {player}}, {@code %player%} and
     * {@code {region}}, case-insensitively and tolerant of mixed-layout
     * typos ({@code {рlayer}} with a Cyrillic р is visually identical to
     * {@code {player}} when typed on a Russian keyboard).
     */
    static String applyPlaceholders(String text, String playerName, String regionId) {
        if (text == null || text.isEmpty()) return text;
        String out = text.replace("{player}", playerName).replace("%player%", playerName).replace("{region}", regionId);
        out = replaceLoose(out, "player", playerName);
        return replaceLoose(out, "region", regionId);
    }
    private static String replaceLoose(String text, String token, String value) {
        Matcher m = TOKEN.matcher(text);
        StringBuffer sb = new StringBuffer();
        boolean found = false;
        while (m.find()) {
            if (deCyrillic(m.group(1)).equals(token)) {
                m.appendReplacement(sb, Matcher.quoteReplacement(value));
                found = true;
            } else {
                m.appendReplacement(sb, Matcher.quoteReplacement(m.group()));
            }
        }
        if (!found) return text;
        m.appendTail(sb);
        return sb.toString();
    }
    /** Lowercases and maps Cyrillic lookalikes to Latin so {рlayer} matches "player". */
    private static String deCyrillic(String s) {
        String lower = s.toLowerCase(Locale.ROOT);
        StringBuilder sb = new StringBuilder(lower.length());
        for (int i = 0; i < lower.length(); i++) {
            char c = lower.charAt(i);
            sb.append(switch (c) {
                case 'а' -> 'a'; case 'в' -> 'b'; case 'с' -> 'c'; case 'е' -> 'e';
                case 'ё' -> 'e'; case 'р' -> 'p'; case 'о' -> 'o'; case 'х' -> 'x';
                case 'у' -> 'y'; case 'к' -> 'k'; case 'м' -> 'm'; case 'н' -> 'h';
                case 'т' -> 't'; case 'і' -> 'i'; case 'ј' -> 'j';
                default -> c;
            });
        }
        return sb.toString();
    }
    /**
     * A player logging in already inside a region never crosses a boundary,
     * so greet them explicitly: greeting fires for every region at the join
     * position (same text rules as a normal entry, no API enter event).
     */
    @EventHandler(priority=EventPriority.MONITOR, ignoreCancelled=true)
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        if (player == null) return;
        var level = player.getLevel();
        if (level == null) return;
        List<Region> inside;
        synchronized (regions) {
            inside = regions.at(level.getFolderName(), player.getFloorX(), player.getFloorY(), player.getFloorZ());
        }
        message(player, inside, "greeting");
    }
    private void notifyCrossing(Player player, Location from, Location to) {
        if (player == null) return;
        Crossing crossing=crossing(from,to);
        if (crossing == null) return;
        message(player,crossing.leaving,"farewell"); message(player,crossing.entering,"greeting");
    }
    @EventHandler(priority=EventPriority.HIGHEST, ignoreCancelled=true)
    public void onMove(PlayerMoveEvent event) {
        if (!permit(event.getPlayer(),event.getFrom(),event.getTo())) event.setCancelled();
    }
    @EventHandler(priority=EventPriority.MONITOR, ignoreCancelled=true)
    public void afterMove(PlayerMoveEvent event) { notifyCrossing(event.getPlayer(),event.getFrom(),event.getTo()); }
    @EventHandler(priority=EventPriority.HIGHEST, ignoreCancelled=true)
    public void onTeleport(PlayerTeleportEvent event) {
        if (!permit(event.getPlayer(),event.getFrom(),event.getTo())) event.setCancelled();
    }
    @EventHandler(priority=EventPriority.MONITOR, ignoreCancelled=true)
    public void afterTeleport(PlayerTeleportEvent event) { notifyCrossing(event.getPlayer(),event.getFrom(),event.getTo()); }
}
