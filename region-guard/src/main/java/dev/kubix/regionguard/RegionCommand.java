package dev.kubix.regionguard;

import dev.kubix.regionguard.api.SelectionProvider;
import dev.kubix.regionguard.core.*;
import dev.kubix.regionguard.storage.PnxRegionSaver;
import org.powernukkitx.Player;
import org.powernukkitx.command.CommandSender;
import java.util.*;

/** Experimental administrative command handler. */
final class RegionCommand {
    private final RegionGuardPlugin plugin;
    private final RegionManager regions;
    private final FlagRegistry flags;
    private final PnxRegionSaver saver;
    private final SelectionProvider selection;
    RegionCommand(RegionGuardPlugin plugin, RegionManager regions, FlagRegistry flags, PnxRegionSaver saver, SelectionProvider selection) {
        this.plugin = plugin; this.regions = regions; this.flags = flags; this.saver = saver; this.selection = selection;
    }
    private void send(CommandSender sender, String key, String... variables) {
        String text = plugin.message(key);
        for (int i=0; i+1<variables.length; i+=2) text = text.replace("{"+variables[i]+"}", variables[i+1]);
        sender.sendMessage(text);
    }
    boolean execute(CommandSender sender, String[] args) {
        if (!sender.hasPermission("regionguard.admin")) { send(sender,"no-permission"); return true; }
        if (!(sender instanceof Player player)) { send(sender,"player-only"); return true; }
        if (args.length == 0) { send(sender,"usage"); return true; }
        String action = args[0].toLowerCase(Locale.ROOT);
        String world = player.getLevel().getFolderName();
        if (action.equals("list")) {
            String ids = regions.snapshot().stream().filter(r -> r.world().equals(world)).map(Region::id).sorted().reduce((a,b)->a+", "+b).orElse("—");
            send(sender,"list","regions",ids); return true;
        }
        if (action.equals("info") && args.length == 1) {
            List<Region> at = regions.at(world, player.getFloorX(),player.getFloorY(),player.getFloorZ());
            if (at.isEmpty()) send(sender,"not-found"); else info(sender,at.getFirst());
            return true;
        }
        // `/rg flags [id]` — WorldGuard-style flag reference: every known flag, or one region's values.
        if (action.equals("flags")) {
            if (args.length >= 2) {
                String fid = args[1].toLowerCase(Locale.ROOT);
                Region fr = regions.get(world, fid).orElse(null);
                if (fr == null) { send(sender, "not-found"); return true; }
                send(sender, "flags-region", "id", fr.id(), "flags", fr.flags().isEmpty() ? "none" : fr.flags().toString());
            } else {
                send(sender, "flags-all", "flags", String.join(", ", flags.snapshot().keySet()));
            }
            return true;
        }
        if (args.length < 2) { send(sender,"usage"); return true; }
        String id = args[1].toLowerCase(Locale.ROOT);
        if (!id.matches("[a-z0-9_-]{1,48}")) { send(sender,"invalid-id"); return true; }
        Region old = regions.get(world,id).orElse(null);
        if (action.equals("define")) {
            if (old != null) { send(sender,"already-exists"); return true; }
            var selected = selection.selection(player).orElse(null);
            if (selected == null) { send(sender,"selection-missing"); return true; }
            Region r = Region.cuboid(selected.world(),id,selected.x1(),selected.y1(),selected.z1(),selected.x2(),selected.y2(),selected.z2());
            r = r.copy(r.minX(),r.minY(),r.minZ(),r.maxX(),r.maxY(),r.maxZ(),0,null,Set.of(player.getUniqueId()),Set.of(),Map.of(),Map.of());
            regions.put(r); changed(sender,"created",id); return true;
        }
        if (old == null) { send(sender,"not-found"); return true; }
        if (action.equals("info")) { info(sender,old); return true; }
        if (action.equals("delete")) {
            try { regions.remove(world,id); } catch (IllegalStateException e) { send(sender,"has-children"); return true; }
            changed(sender,"deleted",id); return true;
        }
        if (action.equals("redefine")) {
            var sel = selection.selection(player).orElse(null);
            if (sel == null) { send(sender,"selection-missing"); return true; }
            Region box = Region.cuboid(world,id,sel.x1(),sel.y1(),sel.z1(),sel.x2(),sel.y2(),sel.z2());
            put(sender,old.copy(box.minX(),box.minY(),box.minZ(),box.maxX(),box.maxY(),box.maxZ(),old.priority(),old.parent(),old.owners(),old.members(),old.flags(),old.textFlags())); return true;
        }
        if (args.length < 3) { send(sender,"usage"); return true; }
        switch (action) {
            case "addowner", "removeowner", "addmember", "removemember" -> {
                UUID uuid = resolvePlayer(args[2]);
                if (uuid == null) { send(sender,"invalid-player"); return true; }
                Set<UUID> owners = new HashSet<>(old.owners()), members = new HashSet<>(old.members());
                switch (action) { case "addowner" -> owners.add(uuid); case "removeowner" -> owners.remove(uuid); case "addmember" -> members.add(uuid); default -> members.remove(uuid); }
                put(sender,copy(old,old.priority(),old.parent(),owners,members,old.flags(),old.textFlags()));
            }
            case "setpriority" -> {
                int priority;
                try { priority = Integer.parseInt(args[2]); } catch (NumberFormatException e) { send(sender,"invalid-priority"); return true; }
                put(sender,copy(old,priority,old.parent(),old.owners(),old.members(),old.flags(),old.textFlags()));
            }
            case "setparent" -> {
                String parent = args[2].equalsIgnoreCase("none") ? null : args[2].toLowerCase(Locale.ROOT);
                try { put(sender,copy(old,old.priority(),parent,old.owners(),old.members(),old.flags(),old.textFlags())); }
                catch (IllegalArgumentException e) { send(sender,"invalid-parent"); }
            }
            case "flag" -> {
                if (args.length < 4) { send(sender,"invalid-flag"); return true; }
                String name = args[2].toLowerCase(Locale.ROOT); var type = flags.type(name).orElse(null);
                String value = String.join(" ", Arrays.copyOfRange(args,3,args.length));
                var states = new HashMap<>(old.flags()); var texts = new HashMap<>(old.textFlags());
                if (type == null) { send(sender,"invalid-flag"); return true; }
                // Do not let administrators believe that a declared but unimplemented flag protects anything.
                if (!Set.of("build", "block-break", "block-place", "interact", "use", "chest-access", "pvp", "invincible", "mob-spawning",
                        "mob-damage", "creeper-explosion", "tnt", "fire-spread", "lava-fire", "water-flow", "lava-flow", "entry", "exit", "greeting", "farewell",
                        "item-pickup", "item-drop", "lighter", "vehicle-destroy", "other-explosion", "piston-move").contains(name)) {
                    send(sender,"flag-not-implemented"); return true;
                }
                if (value.equalsIgnoreCase("unset")) { states.remove(name); texts.remove(name); }
                else if (type == FlagRegistry.Type.STATE) {
                    try { states.put(name,FlagValue.valueOf(value.toUpperCase(Locale.ROOT))); }
                    catch (IllegalArgumentException e) { send(sender,"invalid-flag"); return true; }
                } else texts.put(name,value);
                put(sender,copy(old,old.priority(),old.parent(),old.owners(),old.members(),states,texts));
                if (!Set.of("build", "block-break", "block-place", "interact").contains(name)) send(sender,"partial-flag");
            }
            default -> send(sender,"usage");
        }
        return true;
    }
    private UUID resolvePlayer(String value) {
        try { return UUID.fromString(value); } catch (IllegalArgumentException ignored) {
            Player online = plugin.getServer().getPlayerExact(value); return online == null ? null : online.getUniqueId();
        }
    }
    private static Region copy(Region r,int priority,String parent,Set<UUID> owners,Set<UUID> members,Map<String,FlagValue> states,Map<String,String> texts) {
        return r.copy(r.minX(),r.minY(),r.minZ(),r.maxX(),r.maxY(),r.maxZ(),priority,parent,owners,members,states,texts);
    }
    private void put(CommandSender sender, Region region) { regions.put(region); changed(sender,"updated",region.id()); }
    private void changed(CommandSender sender, String key, String id) {
        try { saver.saveAsync(); send(sender,key,"id",id); }
        catch (RuntimeException error) { plugin.getLogger().critical("Could not schedule region save",error); send(sender,"save-failed"); }
    }
    private void info(CommandSender sender, Region r) {
        String bounds = r.minX()+","+r.minY()+","+r.minZ()+" → "+r.maxX()+","+r.maxY()+","+r.maxZ();
        send(sender,"info","id",r.id(),"bounds",bounds,"priority",String.valueOf(r.priority()),"parent",String.valueOf(r.parent()),
                "owners",r.owners().toString(),"members",r.members().toString(),"flags",r.flags().toString(),"texts",r.textFlags().toString());
    }
}
