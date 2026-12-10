package dev.kubix.regionguardtest;

import dev.kubix.regionguard.RegionGuardPlugin;
import dev.kubix.regionguard.core.FlagValue;
import dev.kubix.regionguard.storage.RegionFile;
import fr.fastedit.edit.EditEngine;
import fr.fastedit.math.Vec3;
import fr.fastedit.session.SessionManager;
import org.powernukkitx.Player;
import org.powernukkitx.event.block.BlockBreakEvent;
import org.powernukkitx.item.Item;
import org.powernukkitx.level.Level;
import org.powernukkitx.plugin.PluginBase;
import java.util.UUID;

/** Isolated server smoke test only. Unsafe player is not a simulated Bedrock connection. */
public class ServerSmoke extends PluginBase implements org.powernukkitx.event.Listener {
    private static final java.util.List<String> MESSAGES = new java.util.ArrayList<>();
    private int enterCount, leaveCount;
    private boolean cancelEnter;
    @org.powernukkitx.event.EventHandler
    public void onEnter(dev.kubix.regionguard.api.event.RegionEnterEvent event) {
        enterCount++; if (cancelEnter) event.setCancelled();
    }
    @org.powernukkitx.event.EventHandler
    public void onLeave(dev.kubix.regionguard.api.event.RegionLeaveEvent event) { leaveCount++; }
    private static final UUID ID = new UUID(2,3);
    private static Level level;
    public static class FakePlayer extends Player {
        public FakePlayer() { super(null, null); }
        @Override public UUID getUniqueId() { return ID; }
        @Override public String getName() { return "Smoke"; }
        @Override public Level getLevel() { return ServerSmoke.level; }
        @Override public org.powernukkitx.Server getServer() { return org.powernukkitx.Server.getInstance(); }
        @Override public boolean hasPermission(String s) { return s.equals("regionguard.admin"); }
        @Override public boolean hasEffect(org.powernukkitx.entity.effect.EffectType type) { return false; }
        @Override public void sendMessage(String message) { MESSAGES.add(message); }
    }
    private static void check(boolean ok, String why) { if (!ok) throw new AssertionError(why); }
    private static org.powernukkitx.inventory.Inventory inventory(org.powernukkitx.inventory.InventoryHolder holder) {
        return (org.powernukkitx.inventory.Inventory) java.lang.reflect.Proxy.newProxyInstance(
                org.powernukkitx.inventory.Inventory.class.getClassLoader(),
                new Class<?>[]{org.powernukkitx.inventory.Inventory.class},
                (proxy, method, args) -> { if (method.getName().equals("getHolder")) return holder; throw new AssertionError(method); });
    }
    /** Exercise PNX's real hopper pull implementation in the disposable test world. */
    private static void checkHopperPull(int x, boolean expected, FakePlayer player) {
        var hopperPos = new org.powernukkitx.level.Position(x,9,0,level);
        var chestPos = new org.powernukkitx.level.Position(x,10,0,level);
        level.getOrGenerateChunk(x >> 4,0);
        level.setBlock(hopperPos,org.powernukkitx.block.Block.get(org.powernukkitx.block.BlockID.HOPPER),false,false);
        level.setBlock(chestPos,org.powernukkitx.block.Block.get(org.powernukkitx.block.BlockID.CHEST),false,false);
        var hopper = (org.powernukkitx.blockentity.BlockEntityHopper)org.powernukkitx.blockentity.BlockEntity.createBlockEntity(
                org.powernukkitx.blockentity.BlockEntity.HOPPER,hopperPos);
        var chest = (org.powernukkitx.blockentity.BlockEntityChest)org.powernukkitx.blockentity.BlockEntity.createBlockEntity(
                org.powernukkitx.blockentity.BlockEntity.CHEST,chestPos);
        check(hopper != null && chest != null, "could not create hopper/chest fixtures");
        try {
            check(chest.getInventory().setItem(0,Item.get(org.powernukkitx.block.BlockID.STONE,0,4)),"fixture chest item");
            if (!expected) check(!chest.getInventory().open(player), "protected chest inventory open");
            boolean pulled = hopper.pullItems(hopper,hopper.getPosition());
            check(pulled == expected, "hopper pull result at " + x);
            check(chest.getInventory().getItem(0).getCount() == (expected ? 3 : 4), "source item count at " + x);
            check(hopper.getInventory().getItem(0).getCount() == (expected ? 1 : 0), "destination item count at " + x);
        } finally {
            hopper.close(); chest.close();
            level.setBlock(hopperPos,org.powernukkitx.block.Block.get(org.powernukkitx.block.BlockID.AIR),false,false);
            level.setBlock(chestPos,org.powernukkitx.block.Block.get(org.powernukkitx.block.BlockID.AIR),false,false);
        }
    }
    /**
     * Exercise the real FastEdit queue with a server-map stand-in, not a
     * network player. Fixtures and cleanup run on the main thread; the
     * scenarios run on a worker that polls, because the engine's planner and
     * continuations hop through the main-thread scheduler, which must stay
     * free while we wait.
     */
    private void checkFastEdit(FakePlayer player, RegionGuardPlugin guard, Runnable continuation) {
        try {
            var mapField=org.powernukkitx.Server.class.getDeclaredField("playerList"); mapField.setAccessible(true);
            @SuppressWarnings("unchecked") var online=(java.util.Map<UUID,Player>)mapField.get(org.powernukkitx.Server.getInstance());
            check(online.putIfAbsent(ID,player)==null,"fake player UUID collision");
            level.getOrGenerateChunk(0,0);
            var stone=org.powernukkitx.block.Block.get(org.powernukkitx.block.BlockID.STONE);
            int[][] fixtures = {{0,18,1},{10,18,1},{11,18,1},{13,18,1},{14,18,1}};
            for (int[] f : fixtures)
                level.setBlock(new org.powernukkitx.level.Position(f[0],f[1],f[2],level), stone, false, false);
            // The "atomic" region starts owned by the player with no flags set:
            // membership keeps every default-allowed check passing until the
            // scenario explicitly denies block-place inside it.
            var api = guard.getRegionManager();
            var atomic = dev.kubix.regionguard.core.Region.cuboid(level.getFolderName(), "atomic", 10,17,0,11,19,2);
            api.put(atomic.copy(atomic.minX(),atomic.minY(),atomic.minZ(),atomic.maxX(),atomic.maxY(),atomic.maxZ(),
                    0,null,java.util.Set.of(ID),java.util.Set.of(),java.util.Map.of(),java.util.Map.of()));
            final Throwable[] failure = new Throwable[1];
            // NOTE: never block the main thread here — the engine's planner and
            // continuations are delivered by the main-thread scheduler.
            Thread worker = new Thread(() -> {
                try { fastEditScenarios(player, guard); }
                catch (Throwable t) { failure[0] = t; }
                finally {
                    getServer().getScheduler().scheduleTask(this, () -> {
                        try {
                            var air=org.powernukkitx.block.Block.get(org.powernukkitx.block.BlockID.AIR);
                            for (int[] f : fixtures)
                                level.setBlock(new org.powernukkitx.level.Position(f[0],f[1],f[2],level), air, false, false);
                            try { api.remove(level.getFolderName(),"atomic"); } catch (Throwable ignored) {}
                            online.remove(ID,player);
                            if (failure[0] != null) {
                                if (failure[0] instanceof AssertionError a) throw a;
                                throw new AssertionError("FastEdit scenarios failed: " + failure[0], failure[0]);
                            }
                            continuation.run();
                        } catch (Throwable error) {
                            getLogger().critical("SERVER_SMOKE_FAILED", error);
                        }
                    });
                }
            }, "smoke-fastedit");
            worker.start();
        } catch (Throwable error) {
            getLogger().critical("SERVER_SMOKE_FAILED", error);
        }
    }

    /** All-or-nothing semantics: pre-flight rejection, atomic apply/undo/redo, write-time abort. */
    private static void fastEditScenarios(FakePlayer player, RegionGuardPlugin guard) throws Exception {
        var engine = EditEngine.get();
        var gold = org.powernukkitx.block.Block.get(org.powernukkitx.block.BlockID.GOLD_BLOCK);
        var stoneId = org.powernukkitx.block.BlockID.STONE;
        var goldId = org.powernukkitx.block.BlockID.GOLD_BLOCK;
        var undo = new fr.fastedit.edit.UndoBuffer();
        var done = new java.util.concurrent.atomic.AtomicInteger(-1);
        var err = new java.util.concurrent.atomic.AtomicReference<String>();
        // A: a partially protected edit is rejected BEFORE anything is queued.
        engine.submit(ID, level, es -> {
            es.plan(new Vec3(0,18,1), gold.getBlockState());   // inside "smoke" (block-break deny)
            es.plan(new Vec3(10,18,1), gold.getBlockState());  // outside every region
        }, n -> done.set(n), t -> err.set(String.valueOf(t.getMessage())), undo);
        awaitTerminal(done, err, "pre-flight rejection");
        check(done.get() == -1, "rejected edit must not report success");
        check(err.get() != null && err.get().contains("denied by edit protection"),
            "rejection reason: " + err.get());
        check(level.getBlockIdAt(0,18,1).equals(stoneId) && level.getBlockIdAt(10,18,1).equals(stoneId),
            "rejected edit changed nothing");
        check(undo.undoSize() == 0 && undo.redoSize() == 0, "rejected edit pushed no history");

        // B: an allowed edit applies atomically; undo and redo move the whole structure.
        done.set(-1); err.set(null);
        engine.submit(ID, level, es -> {
            es.plan(new Vec3(10,18,1), gold.getBlockState());
            es.plan(new Vec3(11,18,1), gold.getBlockState());
        }, n -> done.set(n), t -> err.set(String.valueOf(t.getMessage())), undo);
        awaitTerminal(done, err, "atomic apply");
        check(err.get() == null && done.get() == 2, "apply result " + done.get() + "/" + err.get());
        check(level.getBlockIdAt(10,18,1).equals(goldId) && level.getBlockIdAt(11,18,1).equals(goldId),
            "apply wrote both blocks");
        check(undo.undoSize() == 1, "one history entry after apply");

        done.set(-1); err.set(null);
        engine.undo(ID, undo, n -> done.set(n), e -> err.set(e));
        awaitTerminal(done, err, "atomic undo");
        check(err.get() == null && done.get() == 2, "undo result " + done.get() + "/" + err.get());
        check(level.getBlockIdAt(10,18,1).equals(stoneId) && level.getBlockIdAt(11,18,1).equals(stoneId),
            "undo restored both blocks");
        check(undo.undoSize() == 0 && undo.redoSize() == 1, "undo moved history to redo");

        done.set(-1); err.set(null);
        engine.redo(ID, undo, n -> done.set(n), e -> err.set(e));
        awaitTerminal(done, err, "atomic redo");
        check(err.get() == null && done.get() == 2, "redo result " + done.get() + "/" + err.get());
        check(level.getBlockIdAt(10,18,1).equals(goldId) && level.getBlockIdAt(11,18,1).equals(goldId),
            "redo reapplied both blocks");
        check(undo.undoSize() == 1 && undo.redoSize() == 0, "redo moved history back");

        // D: protection appearing after the edit → undo rejected, history kept.
        guard.onCommand(player, null, "rg", new String[]{"flag","atomic","block-place","deny"});
        done.set(-1); err.set(null);
        engine.undo(ID, undo, n -> done.set(n), e -> err.set(e));
        awaitTerminal(done, err, "protected undo rejection");
        check(done.get() == -1 && err.get() != null && err.get().contains("rejected"),
            "undo rejection reason: " + err.get());
        check(level.getBlockIdAt(10,18,1).equals(goldId) && level.getBlockIdAt(11,18,1).equals(goldId),
            "rejected undo changed nothing");
        check(undo.undoSize() == 1, "history kept after rejected undo");

        guard.onCommand(player, null, "rg", new String[]{"flag","atomic","block-place","unset"});
        done.set(-1); err.set(null);
        engine.undo(ID, undo, n -> done.set(n), e -> err.set(e));
        awaitTerminal(done, err, "undo after unsetting the flag");
        check(err.get() == null && done.get() == 2, "undo after unset result " + done.get() + "/" + err.get());
        check(level.getBlockIdAt(10,18,1).equals(stoneId) && level.getBlockIdAt(11,18,1).equals(stoneId),
            "undo after unset restored both blocks");
        check(undo.undoSize() == 0 && undo.redoSize() == 1, "history moved to redo after undo");

        done.set(-1); err.set(null);
        engine.redo(ID, undo, n -> done.set(n), e -> err.set(e));
        awaitTerminal(done, err, "final redo");
        check(err.get() == null && done.get() == 2, "final redo result " + done.get() + "/" + err.get());
        check(level.getBlockIdAt(10,18,1).equals(goldId) && level.getBlockIdAt(11,18,1).equals(goldId),
            "final redo reapplied both blocks");

        // C: a denial that appears only at write time (regions changed between
        // planning and applying) aborts the job and rolls back every write.
        var counter = new int[]{1};
        int planCalls = 2;  // pre-flight consults each planned block once
        var raceGuard = engine.protection().register(
            (uuid, world, pos) -> counter[0]++ <= planCalls + 1);  // allow the2 plans + first write, deny the second
        try {
            int historyBefore = undo.undoSize();
            done.set(-1); err.set(null);
            engine.submit(ID, level, es -> {
                es.plan(new Vec3(13,18,1), gold.getBlockState());
                es.plan(new Vec3(14,18,1), gold.getBlockState());
            }, n -> done.set(n), t -> err.set(String.valueOf(t.getMessage())), undo);
            awaitTerminal(done, err, "write-time abort");
            check(done.get() == -1, "aborted edit must not report success");
            check(err.get() != null && err.get().contains("aborted"), "abort reason: " + err.get());
            check(level.getBlockIdAt(13,18,1).equals(stoneId) && level.getBlockIdAt(14,18,1).equals(stoneId),
                "aborted edit rolled back every write");
            check(undo.undoSize() == historyBefore, "aborted edit pushed no history");
        } finally {
            raceGuard.close();
        }
    }

    /** Poll until the engine reports a terminal callback (success or failure). */
    private static void awaitTerminal(java.util.concurrent.atomic.AtomicInteger done,
                                      java.util.concurrent.atomic.AtomicReference<String> err,
                                      String what) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 30_000;
        while (done.get() < 0 && err.get() == null) {
            if (System.currentTimeMillis() > deadline)
                throw new AssertionError("timeout waiting for " + what);
            Thread.sleep(5);
        }
    }
    @Override public void onEnable() {
        getServer().getPluginManager().registerEvents(this,this);
        getServer().getScheduler().scheduleDelayedTask(this, () -> {
            try { runTest(); } catch (Throwable error) { getLogger().critical("SERVER_SMOKE_FAILED", error); }
        }, 40);
    }
    private void runTest() throws Exception {
        var guard = (RegionGuardPlugin)getServer().getPluginManager().getPlugin("RegionGuard");
        check(guard != null && guard.isEnabled(), "guard not enabled");
        level = getServer().getDefaultLevel();
        var f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe"); f.setAccessible(true);
        var unsafe = (sun.misc.Unsafe)f.get(null);
        var player = (FakePlayer)unsafe.allocateInstance(FakePlayer.class);
        var session = SessionManager.get().of(player);
        session.setPos1(level, new Vec3(-2, 10, -2)); session.setPos2(level, new Vec3(2, 20, 2));
        guard.onCommand(player, null, "rg", new String[]{"define", "smoke"});
        var region = guard.getRegionManager().get(level.getFolderName(),"smoke").orElseThrow();
        check(region.owners().contains(ID), "owner not saved");
        guard.onCommand(player, null, "rg", new String[]{"flag", "smoke", "unknown-flag", "deny"});
        check(!guard.getRegionManager().get(level.getFolderName(), "smoke").orElseThrow().flags().containsKey("unknown-flag"), "unknown flag must be rejected");
        guard.onCommand(player, null, "rg", new String[]{"flag", "smoke", "chest-access", "deny"});
        check(guard.getRegionManager().get(level.getFolderName(), "smoke").orElseThrow().flags().get("chest-access") == FlagValue.DENY, "chest flag missing");
        guard.onCommand(player, null, "rg", new String[]{"setpriority", "smoke", "7"});
        check(guard.getRegionManager().get(level.getFolderName(), "smoke").orElseThrow().priority() == 7, "priority missing");
        guard.onCommand(player, null, "rg", new String[]{"define", "child"});
        guard.onCommand(player, null, "rg", new String[]{"setparent", "child", "smoke"});
        guard.onCommand(player, null, "rg", new String[]{"setparent", "smoke", "child"});
        check(guard.getRegionManager().get(level.getFolderName(), "smoke").orElseThrow().parent() == null, "cycle allowed");
        guard.onCommand(player, null, "rg", new String[]{"delete", "smoke"});
        check(guard.getRegionManager().get(level.getFolderName(), "smoke").isPresent(), "parent with child deleted");
        var insideLocation = new org.powernukkitx.level.Location(0,15,0,level);
        var outsideLocation = new org.powernukkitx.level.Location(20,15,20,level);
        guard.onCommand(player,null,"rg",new String[]{"flag","smoke","entry","deny"});
        var move = new org.powernukkitx.event.player.PlayerMoveEvent(player,outsideLocation,insideLocation);
        getServer().getPluginManager().callEvent(move);
        check(move.isCancelled() && enterCount == 0, "entry deny event");
        guard.onCommand(player,null,"rg",new String[]{"flag","smoke","entry","unset"});
        guard.onCommand(player,null,"rg",new String[]{"flag","smoke","greeting","Hello", "{region}"});
        MESSAGES.clear();
        move = new org.powernukkitx.event.player.PlayerMoveEvent(player,outsideLocation,insideLocation);
        getServer().getPluginManager().callEvent(move);
        check(!move.isCancelled() && enterCount==2 && MESSAGES.contains("Hello smoke"), "entry API events and greeting");
        cancelEnter=true;
        move = new org.powernukkitx.event.player.PlayerMoveEvent(player,outsideLocation,insideLocation);
        getServer().getPluginManager().callEvent(move);
        check(move.isCancelled(), "custom entry cancellation"); cancelEnter=false;
        guard.onCommand(player,null,"rg",new String[]{"flag","smoke","exit","deny"});
        var teleport = new org.powernukkitx.event.player.PlayerTeleportEvent(player,insideLocation,outsideLocation,
                org.powernukkitx.event.player.PlayerTeleportEvent.TeleportCause.PLUGIN);
        getServer().getPluginManager().callEvent(teleport);
        check(teleport.isCancelled() && leaveCount==0, "exit deny event");
        guard.onCommand(player,null,"rg",new String[]{"flag","smoke","exit","unset"});
        teleport = new org.powernukkitx.event.player.PlayerTeleportEvent(player,insideLocation,outsideLocation,
                org.powernukkitx.event.player.PlayerTeleportEvent.TeleportCause.PLUGIN);
        getServer().getPluginManager().callEvent(teleport);
        check(!teleport.isCancelled() && leaveCount==2, "leave API events");
        guard.onCommand(player, null, "rg", new String[]{"flag", "smoke", "block-break", "deny"});
        check(guard.getRegionManager().resolveFlag(level.getFolderName(),0,15,0,"block-break").orElseThrow() == FlagValue.DENY,"flag missing");
        // Construct a real block: recent PNX versions need its BlockDefinition
        // initialized when BlockBreakEvent calculates the XP drop.
        var block = org.powernukkitx.block.Block.get(org.powernukkitx.block.BlockID.STONE);
        block.x=0; block.y=15; block.z=0; block.setLevel(level);
        var event = new BlockBreakEvent(player,block,null,new Item[0]);
        getServer().getPluginManager().callEvent(event);
        check(event.isCancelled(), "listener did not cancel break");
        guard.onCommand(player, null, "rg", new String[]{"flag", "smoke", "pvp", "deny"});
        player.x=0; player.y=15; player.z=0;
        var damage = new org.powernukkitx.event.entity.EntityDamageByChildEntityEvent(player, player, player,
                org.powernukkitx.event.entity.EntityDamageEvent.DamageCause.PROJECTILE, 5);
        getServer().getPluginManager().callEvent(damage);
        check(damage.isCancelled(), "base damage listener did not handle child event");
        var water = (org.powernukkitx.block.BlockFlowingWater) unsafe.allocateInstance(org.powernukkitx.block.BlockFlowingWater.class);
        water.x=50; water.y=15; water.z=50; water.setLevel(level);
        var flow = new org.powernukkitx.event.block.LiquidFlowEvent(block, water, 0);
        getServer().getPluginManager().callEvent(flow);
        check(flow.isCancelled(), "protected liquid flow event");
        var tnt = (org.powernukkitx.entity.item.EntityTnt) unsafe.allocateInstance(org.powernukkitx.entity.item.EntityTnt.class);
        var boom = new org.powernukkitx.event.entity.EntityExplodeEvent(tnt,
                new org.powernukkitx.level.Position(50,15,50,level), new java.util.ArrayList<>(java.util.List.of(block)), 100);
        getServer().getPluginManager().callEvent(boom);
        check(!boom.isCancelled() && boom.getBlockList().isEmpty(), "explosion filtering");
        var hopper = (org.powernukkitx.blockentity.BlockEntityHopper) unsafe.allocateInstance(org.powernukkitx.blockentity.BlockEntityHopper.class);
        hopper.x=50; hopper.y=15; hopper.z=50; hopper.setLevel(level);
        var chest = (org.powernukkitx.blockentity.BlockEntityChest) unsafe.allocateInstance(org.powernukkitx.blockentity.BlockEntityChest.class);
        chest.x=0; chest.y=15; chest.z=0; chest.setLevel(level);
        var chestInv = inventory(chest); var hopperInv = inventory(hopper);
        var transfer = new org.powernukkitx.event.inventory.InventoryMoveItemEvent(chestInv,hopperInv,hopper,null,
                org.powernukkitx.event.inventory.InventoryMoveItemEvent.Action.SLOT_CHANGE);
        getServer().getPluginManager().callEvent(transfer);
        check(transfer.isCancelled(), "hopper transfer from protected container");
        var item = (org.powernukkitx.entity.item.EntityItem) unsafe.allocateInstance(org.powernukkitx.entity.item.EntityItem.class);
        item.x=0; item.y=15; item.z=0; item.setLevel(level);
        var pickup = new org.powernukkitx.event.inventory.InventoryPickupItemEvent(hopperInv,item);
        getServer().getPluginManager().callEvent(pickup);
        check(pickup.isCancelled(), "hopper pickup from protected area");
        checkHopperPull(0,false,player);
        checkHopperPull(10,true,player);
        // The FastEdit scenarios hop through the main-thread scheduler, so this
        // method must RETURN and let main keep ticking; the continuation runs
        // on main once the worker reports done.
        checkFastEdit(player, guard, () -> finishSmoke(guard, player));
    }

    /** Final assertions, run on the main thread after the FastEdit worker finished. */
    private void finishSmoke(RegionGuardPlugin guard, FakePlayer player) {
        try {
            check(!EditEngine.get().protection().mayEdit(ID,level,new Vec3(0,15,0)), "offline player must be denied");
            var api = guard.getRegionManager();
            api.put(dev.kubix.regionguard.core.Region.cuboid(level.getFolderName(), "api", 50,10,50,51,11,51));
            var extraGuard = EditEngine.get().protection().register((uuid, world, position) -> true);
            getServer().getPluginManager().disablePlugin(guard);
            try { api.remove(level.getFolderName(),"api"); throw new AssertionError("write after disable"); }
            catch (IllegalStateException expected) { }
            check(!EditEngine.get().protection().mayEdit(ID,level,new Vec3(0,15,0)), "missing required guard must deny even with optional allow");
            extraGuard.close();
            var saved = new RegionFile(guard.getDataFolder().toPath().resolve("regions.json")).load();
            check(saved.stream().anyMatch(r -> r.id().equals("smoke") && r.flags().get("block-break") == FlagValue.DENY), "final save missing");
            check(saved.stream().anyMatch(r -> r.id().equals("api")), "API region not saved");
            getLogger().info("SERVER_SMOKE_PASSED");
        } catch (Throwable error) {
            getLogger().critical("SERVER_SMOKE_FAILED", error);
        }
    }
}
