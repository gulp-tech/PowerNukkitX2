package dev.kubix.regionguard.protection;

import dev.kubix.regionguard.core.*;
import org.powernukkitx.Player;
import org.powernukkitx.blockentity.BlockEntityChest;
import org.powernukkitx.event.inventory.InventoryOpenEvent;
import org.powernukkitx.event.inventory.InventoryPickupItemEvent;
import org.powernukkitx.event.player.PlayerDropItemEvent;
import org.powernukkitx.entity.item.EntityItem;
import org.powernukkitx.item.Item;
import org.powernukkitx.item.ItemID;
import org.powernukkitx.inventory.Inventory;
import org.powernukkitx.inventory.InventoryHolder;
import org.powernukkitx.block.BlockStone;
import org.powernukkitx.event.block.BlockBreakEvent;
import org.powernukkitx.event.block.BlockPlaceEvent;
import org.powernukkitx.event.player.PlayerBucketEmptyEvent;
import org.powernukkitx.event.player.PlayerInteractEvent;
import org.powernukkitx.level.Level;
import org.powernukkitx.level.format.LevelProviderFactory;
import org.powernukkitx.math.BlockFace;
import java.util.*;

/** Uses real PNX event classes with uninitialized stand-in Player/Level objects, not a running server. */
public final class PlayerProtectionListenerTest {
    private static final UUID ID = new UUID(1,2);
    private static boolean bypass;
    public static final class TestPlayer extends Player {
        public TestPlayer() { super(null, null); }
        @Override public UUID getUniqueId() { return ID; }
        @Override public boolean hasPermission(String permission) { return bypass; }
    }
    public static final class TestBlock extends BlockStone {
        @Override public int getDropExp() { return 0; }
    }
    public static final class TestLevel extends Level {
        public TestLevel() { super(null, "", "", 0, (LevelProviderFactory)null, null); }
        @Override public String getFolderName() { return "world"; }
    }
    public static class TestChest extends BlockEntityChest {
        boolean paired; BlockEntityChest other;
        public TestChest() { super(null,null); }
        @Override public boolean isPaired() { return paired; }
        @Override public BlockEntityChest getPair() { return other; }
    }
    private static Inventory inventory(InventoryHolder holder) {
        return (Inventory)java.lang.reflect.Proxy.newProxyInstance(Inventory.class.getClassLoader(), new Class<?>[]{Inventory.class},
                (proxy,method,args)-> { if (method.getName().equals("getHolder")) return holder; throw new AssertionError(method); });
    }
    private static void check(boolean ok, String reason) { if (!ok) throw new AssertionError(reason); }
    public static void main(String[] args) throws Exception {
        var f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe"); f.setAccessible(true);
        var u = (sun.misc.Unsafe) f.get(null);
        var player = (TestPlayer)u.allocateInstance(TestPlayer.class);
        var level = (TestLevel)u.allocateInstance(TestLevel.class);
        var protectedBlock = (TestBlock)u.allocateInstance(TestBlock.class);
        protectedBlock.x = 0; protectedBlock.y = 20; protectedBlock.z = 0; protectedBlock.setLevel(level);
        var outside = (TestBlock)u.allocateInstance(TestBlock.class);
        outside.x = 100; outside.y = 20; outside.z = 100; outside.setLevel(level);
        var manager = new ChunkRegionManager();
        manager.put(Region.cuboid("world", "test", -10,0,-10,10,100,10));
        var listener = new PlayerProtectionListener(new RegionPolicy(manager));
        var place = new BlockPlaceEvent(player, protectedBlock, protectedBlock, outside, null);
        listener.onPlace(place); check(place.isCancelled(), "place in private");
        var brk = new BlockBreakEvent(player, protectedBlock, null, new org.powernukkitx.item.Item[0]);
        listener.onBreak(brk); check(brk.isCancelled(), "break in private");
        var interact = new PlayerInteractEvent(player, null, protectedBlock, BlockFace.UP, PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK);
        listener.onInteract(interact); check(interact.isCancelled(), "interact in private");
        var bucket = new PlayerBucketEmptyEvent(player, protectedBlock, BlockFace.UP, outside, null, null);
        listener.onBucketEmpty(bucket); check(bucket.isCancelled(), "cross-boundary bucket");
        var outsidePlace = new BlockPlaceEvent(player, outside, outside, outside, null);
        listener.onPlace(outsidePlace); check(!outsidePlace.isCancelled(), "outside");
        var air = new PlayerInteractEvent(player, null, protectedBlock, BlockFace.UP, PlayerInteractEvent.Action.RIGHT_CLICK_AIR);
        listener.onInteract(air); check(!air.isCancelled(), "synthetic air target");
        var region=manager.get("world","test").orElseThrow();
        manager.put(region.copy(region.minX(),region.minY(),region.minZ(),region.maxX(),region.maxY(),region.maxZ(),0,null,
                Set.of(),Set.of(),Map.of("use",FlagValue.ALLOW,"chest-access",FlagValue.DENY),Map.of()));
        interact = new PlayerInteractEvent(player,null,protectedBlock,BlockFace.UP,PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK);
        listener.onInteract(interact); check(!interact.isCancelled(), "explicit use allow");
        var chest=(TestChest)u.allocateInstance(TestChest.class); chest.x=100; chest.y=20; chest.z=100; chest.setLevel(level);
        var other=(TestChest)u.allocateInstance(TestChest.class); other.x=0; other.y=20; other.z=0; other.setLevel(level);
        chest.paired=true; chest.other=other;
        var open=new InventoryOpenEvent(inventory(chest),player); listener.onInventoryOpen(open); check(open.isCancelled(),"double chest protected half");
        chest.other=null; open=new InventoryOpenEvent(inventory(chest),player); listener.onInventoryOpen(open); check(open.isCancelled(),"missing paired half");
        chest.paired=false; open=new InventoryOpenEvent(inventory(chest),player); listener.onInventoryOpen(open); check(!open.isCancelled(),"outside chest");
        open=new InventoryOpenEvent(inventory(other),player); listener.onInventoryOpen(open); check(open.isCancelled(),"chest-access deny");
        open=new InventoryOpenEvent(inventory(null),player); listener.onInventoryOpen(open); check(!open.isCancelled(),"virtual GUI unaffected");
        bypass = true;
        open=new InventoryOpenEvent(inventory(other),player); listener.onInventoryOpen(open); check(!open.isCancelled(),"container bypass");
        var bypassPlace = new BlockPlaceEvent(player, protectedBlock, protectedBlock, outside, null);
        listener.onPlace(bypassPlace); check(!bypassPlace.isCancelled(), "bypass");
        // item-pickup / item-drop: WorldGuard default-allow semantics
        bypass = false;
        var item=(EntityItem)u.allocateInstance(EntityItem.class);
        item.x=0; item.y=20; item.z=0; item.setLevel(level);
        var pick=new InventoryPickupItemEvent(inventory(player),item);
        listener.onPickup(pick); check(!pick.isCancelled(), "pickup default allow");
        manager.put(region.copy(region.minX(),region.minY(),region.minZ(),region.maxX(),region.maxY(),region.maxZ(),0,null,
                Set.of(),Set.of(),Map.of("item-pickup",FlagValue.DENY,"item-drop",FlagValue.DENY),Map.of()));
        pick=new InventoryPickupItemEvent(inventory(player),item);
        listener.onPickup(pick); check(pick.isCancelled(), "pickup deny");
        player.setLevel(level); player.x=0; player.y=20; player.z=0;
        var drop=new PlayerDropItemEvent(player, Item.get(ItemID.STICK));
        listener.onDrop(drop); check(drop.isCancelled(), "drop deny");
        bypass = true;
        pick=new InventoryPickupItemEvent(inventory(player),item);
        listener.onPickup(pick); check(!pick.isCancelled(), "pickup bypass");
        drop=new PlayerDropItemEvent(player, Item.get(ItemID.STICK));
        listener.onDrop(drop); check(!drop.isCancelled(), "drop bypass");
        bypass = false;
        manager.put(region.copy(region.minX(),region.minY(),region.minZ(),region.maxX(),region.maxY(),region.maxZ(),0,null,
                Set.of(),Set.of(),Map.of("use",FlagValue.ALLOW),Map.of()));
        pick=new InventoryPickupItemEvent(inventory(player),item);
        listener.onPickup(pick); check(!pick.isCancelled(), "pickup flag removed -> allow");
        drop=new PlayerDropItemEvent(player, Item.get(ItemID.STICK));
        listener.onDrop(drop); check(!drop.isCancelled(), "drop flag removed -> allow");
        System.out.println("PlayerProtectionListener tests passed");
    }
}
