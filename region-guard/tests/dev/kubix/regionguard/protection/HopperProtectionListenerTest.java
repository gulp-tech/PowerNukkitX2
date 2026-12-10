package dev.kubix.regionguard.protection;

import dev.kubix.regionguard.core.ChunkRegionManager;
import dev.kubix.regionguard.core.Region;
import org.powernukkitx.block.BlockComposter;
import org.powernukkitx.blockentity.BlockEntityChest;
import org.powernukkitx.blockentity.BlockEntityHopper;
import org.powernukkitx.entity.item.EntityItem;
import org.powernukkitx.event.block.ComposterEmptyEvent;
import org.powernukkitx.event.inventory.InventoryMoveItemEvent;
import org.powernukkitx.event.inventory.InventoryPickupItemEvent;
import org.powernukkitx.inventory.Inventory;
import org.powernukkitx.inventory.InventoryHolder;
import org.powernukkitx.level.Level;
import org.powernukkitx.level.Position;
import org.powernukkitx.level.format.LevelProviderFactory;
import java.lang.reflect.Proxy;

/** Actual event objects and stand-ins; not a live world or a Bedrock client. */
public class HopperProtectionListenerTest {
    public static class TestLevel extends Level {
        public TestLevel() { super(null,"","",0,(LevelProviderFactory)null,null); }
        @Override public String getFolderName() { return "world"; }
    }
    public static class TestChest extends BlockEntityChest {
        boolean paired;
        BlockEntityChest other;
        public TestChest() { super(null,null); }
        @Override public boolean isPaired() { return paired; }
        @Override public BlockEntityChest getPair() { return other; }
    }
    private static sun.misc.Unsafe unsafe;
    private static <T extends Position> T at(Class<T> type, Level level, int x) throws Exception {
        T p=type.cast(unsafe.allocateInstance(type)); p.x=x; p.y=10; p.z=0; p.setLevel(level); return p;
    }
    private static Inventory inventory(InventoryHolder holder) {
        return (Inventory)Proxy.newProxyInstance(Inventory.class.getClassLoader(), new Class<?>[]{Inventory.class},
                (proxy, method, args) -> { if (method.getName().equals("getHolder")) return holder; throw new AssertionError(method); });
    }
    private static InventoryMoveItemEvent move(Inventory source, Inventory target, InventoryHolder hopper) {
        return new InventoryMoveItemEvent(source,target,hopper,null,InventoryMoveItemEvent.Action.SLOT_CHANGE);
    }
    private static void check(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
    public static void main(String[] args) throws Exception {
        var field=sun.misc.Unsafe.class.getDeclaredField("theUnsafe"); field.setAccessible(true); unsafe=(sun.misc.Unsafe)field.get(null);
        var level=(Level)unsafe.allocateInstance(TestLevel.class);
        var manager=new ChunkRegionManager(); manager.put(Region.cuboid("world","r",-5,0,-5,5,20,5));
        var listener=new HopperProtectionListener(manager);
        var hopper=at(BlockEntityHopper.class,level,20);
        var outside=at(TestChest.class,level,15); var inside=at(TestChest.class,level,0);
        var hopperInv=inventory(hopper); var outInv=inventory(outside); var inInv=inventory(inside);
        var event=move(inInv,hopperInv,hopper); listener.onMove(event); check(event.isCancelled(),"pull from protected inventory");
        event=move(hopperInv,inInv,hopper); listener.onMove(event); check(event.isCancelled(),"push into protected inventory");
        event=move(outInv,hopperInv,hopper); listener.onMove(event); check(!event.isCancelled(),"outside transfer");
        outside.paired=true; outside.other=inside;
        event=move(outInv,hopperInv,hopper); listener.onMove(event); check(event.isCancelled(),"protected other half of double chest");
        outside.other=null;
        event=move(outInv,hopperInv,hopper); listener.onMove(event); check(event.isCancelled(),"missing paired half");
        outside.paired=false;
        event=move(inventory(null),hopperInv,hopper); listener.onMove(event); check(event.isCancelled(),"unknown holder");
        hopper.x=0;
        event=move(outInv,hopperInv,hopper); listener.onMove(event); check(event.isCancelled(),"protected hopper");
        hopper.x=20;
        event=move(inInv,outInv,outside); listener.onMove(event); check(!event.isCancelled(),"non-hopper move unaffected");
        var item=at(EntityItem.class,level,0);
        var pickup=new InventoryPickupItemEvent(hopperInv,item); listener.onPickup(pickup); check(pickup.isCancelled(),"protected item pickup");
        item.x=15; pickup=new InventoryPickupItemEvent(hopperInv,item); listener.onPickup(pickup); check(!pickup.isCancelled(),"outside pickup");
        hopper.x=0; pickup=new InventoryPickupItemEvent(hopperInv,item); listener.onPickup(pickup); check(pickup.isCancelled(),"protected hopper pickup");
        pickup=new InventoryPickupItemEvent(inInv,item); listener.onPickup(pickup); check(!pickup.isCancelled(),"non-hopper pickup unaffected");
        var composter=at(BlockComposter.class,level,0);
        var empty=new ComposterEmptyEvent(composter,null,null,null,0); listener.onComposterEmpty(empty); check(empty.isCancelled(),"protected automated composter");
        composter.x=15; empty=new ComposterEmptyEvent(composter,null,null,null,0); listener.onComposterEmpty(empty); check(!empty.isCancelled(),"outside composter");
        System.out.println("HopperProtectionListener tests passed");
    }
}
