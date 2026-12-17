package dev.kubix.claimtest;

import dev.kubix.regionguard.RegionGuardPlugin;
import dev.kubix.regionguard.core.BlockClaim;
import dev.kubix.regionguard.core.Region;
import org.powernukkitx.Player;
import org.powernukkitx.block.Block;
import org.powernukkitx.block.BlockID;
import org.powernukkitx.entity.item.EntityTnt;
import org.powernukkitx.entity.item.EntityTntMinecart;
import org.powernukkitx.entity.mob.EntityCreeper;
import org.powernukkitx.event.block.BlockBreakEvent;
import org.powernukkitx.event.block.BlockPlaceEvent;
import org.powernukkitx.event.entity.EntityExplodeEvent;
import org.powernukkitx.item.Item;
import org.powernukkitx.level.Level;
import org.powernukkitx.level.Position;
import org.powernukkitx.plugin.PluginBase;
import java.util.ArrayList;
import java.util.UUID;

/** Simulated events only: no network players and no real TNT priming. */
public class ClaimLocalTest extends PluginBase {
    static Level world;
    static final UUID OWNER = new UUID(111, 222);
    public static class FakePlayer extends Player {
        public FakePlayer() { super(null, null); }
        @Override public UUID getUniqueId() { return OWNER; }
        @Override public Level getLevel() { return world; }
        @Override public boolean hasPermission(String permission) { return false; }
        @Override public boolean isOnline() { return false; }
        @Override public void sendMessage(String message) { }
    }
    public static class OtherPlayer extends FakePlayer {
        @Override public UUID getUniqueId() { return new UUID(333,444); }
        @Override public boolean hasPermission(String permission) { return permission.equals("regionguard.bypass"); }
    }
    static void check(boolean ok, String message) { if (!ok) throw new AssertionError(message); }
    @Override public void onEnable() {
        getServer().getScheduler().scheduleDelayedTask(this, () -> { try { start(); } catch (Throwable t) { fail(t); } }, 40);
    }
    void fail(Throwable error) {
        getLogger().critical("CLAIM_TEST_FAILED", error);
        getServer().getScheduler().scheduleDelayedTask(this, () -> getServer().shutdown(), 20);
    }
    void pass(String what) { getLogger().info("CLAIM_TEST_CHECK " + what); }
    void start() throws Exception {
        var guard = (RegionGuardPlugin)getServer().getPluginManager().getPlugin("RegionGuard");
        check(guard != null && guard.isEnabled(), "RegionGuard is not active");
        world = getServer().getDefaultLevel();
        check(world != null, "no world");
        int x=160,y=100,z=160;
        world.getOrGenerateChunk(x >> 4,z >> 4);
        for (int dx=-4;dx<=4;dx++) for (int dy=-2;dy<=2;dy++) for (int dz=-2;dz<=2;dz++)
            world.setBlock(x+dx,y+dy,z+dz,Block.get(BlockID.AIR),false,false);
        var f=sun.misc.Unsafe.class.getDeclaredField("theUnsafe"); f.setAccessible(true);
        var unsafe=(sun.misc.Unsafe)f.get(null);
        var owner=(FakePlayer)unsafe.allocateInstance(FakePlayer.class);
        var other=(OtherPlayer)unsafe.allocateInstance(OtherPlayer.class);
        var tnt=(EntityTnt)unsafe.allocateInstance(EntityTnt.class);
        var minecart=(EntityTntMinecart)unsafe.allocateInstance(EntityTntMinecart.class);
        var creeper=(EntityCreeper)unsafe.allocateInstance(EntityCreeper.class);
        var manager=guard.getRegionManager();
        var existing=Region.cuboid(world.getFolderName(),"test_existing",x+10,y,z,x+10,y,z);
        manager.put(existing);
        Block diamond=Block.get(BlockID.DIAMOND_BLOCK); diamond.x=x; diamond.y=y; diamond.z=z; diamond.setLevel(world);
        Block air=world.getBlock(x,y,z);
        var rejected=new BlockPlaceEvent(owner,diamond,air,air,Item.get(BlockID.DIAMOND_BLOCK));
        getServer().getPluginManager().callEvent(rejected);
        check(rejected.isCancelled(),"overlap with ordinary region was allowed");
        var protectedBlast=new EntityExplodeEvent(tnt,new Position(x+10,y,z,world),new ArrayList<>(),100);
        getServer().getPluginManager().callEvent(protectedBlast);
        check(protectedBlast.isCancelled(),"old region TNT protection changed");
        manager.remove(world.getFolderName(),existing.id()); pass("old region and overlap");
        var place=new BlockPlaceEvent(owner,diamond,air,air,Item.get(BlockID.DIAMOND_BLOCK));
        getServer().getPluginManager().callEvent(place);
        check(!place.isCancelled(),"new claim rejected");
        check(world.setBlock(x,y,z,Block.get(BlockID.DIAMOND_BLOCK),false,false),"could not set fixture block");
        var region=manager.at(world.getFolderName(),x,y,z).stream().filter(r -> r.textFlags().containsKey("blockclaim.version")).findFirst().orElseThrow();
        check(BlockClaim.fromRegion(region).radius()==12,"diamond radius");
        getServer().getScheduler().scheduleDelayedTask(this, () -> { try {
            check(manager.get(world.getFolderName(),region.id()).isPresent(),"claim lost after placement");
            var br=new BlockBreakEvent(other,world.getBlock(x,y,z),null,new Item[0]);
            getServer().getPluginManager().callEvent(br);
            check(br.isCancelled(),"non-owner can break the anchor"); pass("creation and non-owner break");
            Position blastPosition=new Position(x+2.5,y+.5,z+.5,world);
            var creepBlast=new EntityExplodeEvent(creeper,blastPosition,new ArrayList<>(),100);
            getServer().getPluginManager().callEvent(creepBlast);
            getServer().getScheduler().scheduleDelayedTask(this, () -> { try {
                check(manager.get(world.getFolderName(),region.id()).isPresent() && !world.getBlock(x,y,z).isAir(),"creeper destroyed anchor");
                var cancelled=new EntityExplodeEvent(tnt,blastPosition,new ArrayList<>(),100); cancelled.setCancelled();
                getServer().getPluginManager().callEvent(cancelled);
                getServer().getScheduler().scheduleDelayedTask(this, () -> { try {
                    check(manager.get(world.getFolderName(),region.id()).isPresent(),"cancelled TNT destroyed claim");
                    world.setBlock(x+1,y,z,Block.get(BlockID.STONE),false,false);
                    getServer().getPluginManager().callEvent(new EntityExplodeEvent(tnt,blastPosition,new ArrayList<>(),100));
                    getServer().getScheduler().scheduleDelayedTask(this, () -> { try {
                        check(manager.get(world.getFolderName(),region.id()).isPresent(),"stone did not block blast");
                        world.setBlock(x+1,y,z,Block.get(BlockID.AIR),false,false);
                        getServer().getPluginManager().callEvent(new EntityExplodeEvent(minecart,blastPosition,new ArrayList<>(),100));
                        getServer().getScheduler().scheduleDelayedTask(this, () -> { try {
                            check(manager.get(world.getFolderName(),region.id()).isEmpty(),"TNT minecart did not remove claim");
                            check(world.getBlock(x,y,z).isAir(),"TNT minecart did not remove block");
                            pass("creeper, cancelled TNT, wall and TNT minecart");
                            getLogger().info("CLAIM_TEST_PASSED (simulated events; drops, actual explosions, piston, wind charge and client holograms were not tested)");
                            getServer().getScheduler().scheduleDelayedTask(this, () -> getServer().shutdown(), 20);
                        } catch(Throwable t) { fail(t); } },4);
                    } catch(Throwable t) { fail(t); } },4);
                } catch(Throwable t) { fail(t); } },4);
            } catch(Throwable t) { fail(t); } },4);
        } catch(Throwable t) { fail(t); } },4);
    }
}
