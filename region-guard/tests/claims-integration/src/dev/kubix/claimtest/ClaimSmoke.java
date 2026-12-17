package dev.kubix.claimtest;

import dev.kubix.regionguard.RegionGuardPlugin;
import dev.kubix.regionguard.core.BlockClaim;
import dev.kubix.regionguard.core.Region;
import org.powernukkitx.Player;
import org.powernukkitx.block.Block;
import org.powernukkitx.block.BlockID;
import org.powernukkitx.event.block.BlockPlaceEvent;
import org.powernukkitx.event.block.BlockBreakEvent;
import org.powernukkitx.event.entity.EntityExplodeEvent;
import org.powernukkitx.entity.item.EntityTnt;
import org.powernukkitx.item.Item;
import org.powernukkitx.level.Level;
import org.powernukkitx.level.Position;
import org.powernukkitx.plugin.PluginBase;
import java.util.ArrayList;
import java.util.UUID;

public class ClaimSmoke extends PluginBase {
    static Level world;
    static final UUID OWNER = new UUID(111, 222);
    public static class FakePlayer extends Player {
        public FakePlayer() { super(null, null); }
        @Override public UUID getUniqueId() { return OWNER; }
        @Override public Level getLevel() { return world; }
        @Override public boolean hasPermission(String p) { return false; }
        @Override public boolean isOnline() { return false; }
        @Override public void sendMessage(String message) { }
    }
    public static class OtherPlayer extends FakePlayer {
        @Override public UUID getUniqueId() { return new UUID(333, 444); }
        @Override public boolean hasPermission(String p) { return p.equals("regionguard.bypass"); }
    }
    static void check(boolean ok, String message) { if (!ok) throw new AssertionError(message); }
    @Override public void onEnable() {
        getServer().getScheduler().scheduleDelayedTask(this, () -> { try { start(); } catch (Throwable e) { fail(e); } }, 40);
    }
    void fail(Throwable e) { getLogger().critical("CLAIM_SMOKE_FAILED", e); }
    void start() throws Exception {
        var guard = (RegionGuardPlugin)getServer().getPluginManager().getPlugin("RegionGuard");
        check(guard != null && guard.isEnabled(), "RegionGuard inactive");
        world = getServer().getDefaultLevel();
        int x = 160, y = 100, z = 160;
        world.getOrGenerateChunk(x >> 4, z >> 4);
        for (int dx = -4; dx <= 4; dx++) for (int dy = -2; dy <= 2; dy++) for (int dz = -2; dz <= 2; dz++)
            world.setBlock(x + dx, y + dy, z + dz, Block.get(BlockID.AIR), false, false);
        var field = sun.misc.Unsafe.class.getDeclaredField("theUnsafe"); field.setAccessible(true);
        var unsafe = (sun.misc.Unsafe)field.get(null);
        FakePlayer player = (FakePlayer)unsafe.allocateInstance(FakePlayer.class);
        Block proposed = Block.get(BlockID.DIAMOND_BLOCK); proposed.x=x; proposed.y=y; proposed.z=z; proposed.setLevel(world);
        Block air = world.getBlock(x, y, z);
        var api = guard.getRegionManager();
        Region existing = Region.cuboid(world.getFolderName(), "claim_smoke_existing", x+10,y,z,x+10,y,z);
        api.put(existing);
        EntityTnt protectedTnt = (EntityTnt)unsafe.allocateInstance(EntityTnt.class);
        var protectedExplosion = new EntityExplodeEvent(protectedTnt, new Position(x+10,y,z,world), new ArrayList<>(), 100);
        getServer().getPluginManager().callEvent(protectedExplosion);
        check(protectedExplosion.isCancelled(), "ordinary RegionGuard explosion protection bypassed");
        var rejected = new BlockPlaceEvent(player,proposed,air,air,Item.get(BlockID.DIAMOND_BLOCK));
        getServer().getPluginManager().callEvent(rejected);
        check(rejected.isCancelled(), "overlap with existing region accepted");
        api.remove(world.getFolderName(), existing.id());
        var place = new BlockPlaceEvent(player,proposed,air,air,Item.get(BlockID.DIAMOND_BLOCK));
        getServer().getPluginManager().callEvent(place);
        check(!place.isCancelled(), "valid placement rejected");
        check(world.setBlock(x,y,z,Block.get(BlockID.DIAMOND_BLOCK),false,false), "world placement");
        var claim = api.at(world.getFolderName(), x,y,z).stream().filter(r -> r.textFlags().containsKey("blockclaim.version")).findFirst().orElseThrow();
        check(BlockClaim.fromRegion(claim).radius()==12, "diamond radius");
        getServer().getScheduler().scheduleDelayedTask(this, () -> { try {
            check(api.get(world.getFolderName(),claim.id()).isPresent(), "claim removed despite successful placement");
            OtherPlayer other = (OtherPlayer)unsafe.allocateInstance(OtherPlayer.class);
            var deniedBreak = new BlockBreakEvent(other, world.getBlock(x,y,z), null, new Item[0]);
            getServer().getPluginManager().callEvent(deniedBreak);
            check(deniedBreak.isCancelled(), "non-owner with bypass removed anchor");
            EntityTnt tnt=(EntityTnt)unsafe.allocateInstance(EntityTnt.class);
            Position p=new Position(x+2.5,y+.5,z+.5,world);
            var cancelled=new EntityExplodeEvent(tnt,p,new ArrayList<>(),100);
            cancelled.setCancelled(); getServer().getPluginManager().callEvent(cancelled);
            check(BlockClaim.fromRegion(api.get(world.getFolderName(),claim.id()).orElseThrow()).durability()==1,"cancelled explosion consumed durability");
            world.setBlock(x+1,y,z,Block.get(BlockID.STONE),false,false);
            var shielded=new EntityExplodeEvent(tnt,p,new ArrayList<>(),100);
            getServer().getPluginManager().callEvent(shielded);
            check(BlockClaim.fromRegion(api.get(world.getFolderName(),claim.id()).orElseThrow()).durability()==1,"wall did not shield claim");
            world.setBlock(x+1,y,z,Block.get(BlockID.AIR),false,false);
            var explosion=new EntityExplodeEvent(tnt,p,new ArrayList<>(),100);
            getServer().getPluginManager().callEvent(explosion);
            check(!explosion.isCancelled(), "claim-only explosion source cancelled");
            check(BlockClaim.fromRegion(api.get(world.getFolderName(),claim.id()).orElseThrow()).durability()==0,"first hit did not consume durability");
            var explosion2=new EntityExplodeEvent(tnt,p,new ArrayList<>(),100);
            getServer().getPluginManager().callEvent(explosion2);
            getServer().getScheduler().scheduleDelayedTask(this, () -> { try {
                check(api.get(world.getFolderName(),claim.id()).isEmpty(), "second blast did not remove claim");
                check(world.getBlock(x,y,z).isAir(), "second blast did not destroy block");
                Block n = Block.get(BlockID.NETHERITE_BLOCK); n.x=x; n.y=y; n.z=z; n.setLevel(world);
                Block empty = world.getBlock(x,y,z);
                var np = new BlockPlaceEvent(player,n,empty,empty,Item.get(BlockID.NETHERITE_BLOCK));
                getServer().getPluginManager().callEvent(np);
                check(!np.isCancelled(), "netherite placement rejected");
                check(world.setBlock(x,y,z,Block.get(BlockID.NETHERITE_BLOCK),false,false), "netherite placement");
                var nr = api.at(world.getFolderName(),x,y,z).stream().filter(r -> r.textFlags().containsKey("blockclaim.version")).findFirst().orElseThrow();
                for (int remaining=2; remaining>=0; remaining--) {
                    getServer().getPluginManager().callEvent(new EntityExplodeEvent(tnt,p,new ArrayList<>(),100));
                    check(BlockClaim.fromRegion(api.get(world.getFolderName(),nr.id()).orElseThrow()).durability()==remaining, "netherite hit " + remaining);
                }
                getServer().getPluginManager().callEvent(new EntityExplodeEvent(tnt,p,new ArrayList<>(),100));
                getServer().getScheduler().scheduleDelayedTask(this, () -> { try {
                    check(api.get(world.getFolderName(),nr.id()).isEmpty() && world.getBlock(x,y,z).isAir(), "fourth blast did not destroy netherite");
                    Block iron = Block.get(BlockID.IRON_BLOCK); iron.x=x; iron.y=y; iron.z=z; iron.setLevel(world);
                    Block a = world.getBlock(x,y,z);
                    var ip = new BlockPlaceEvent(player,iron,a,a,Item.get(BlockID.IRON_BLOCK));
                    getServer().getPluginManager().callEvent(ip);
                    check(!ip.isCancelled(), "iron placement rejected");
                    check(world.setBlock(x,y,z,Block.get(BlockID.IRON_BLOCK),false,false), "iron placement");
                    var ir = api.at(world.getFolderName(),x,y,z).stream().filter(r -> r.textFlags().containsKey("blockclaim.version")).findFirst().orElseThrow();
                    var remove = new BlockBreakEvent(player,world.getBlock(x,y,z),null,new Item[0]);
                    getServer().getPluginManager().callEvent(remove);
                    check(!remove.isCancelled(), "owner break rejected");
                    world.setBlock(x,y,z,Block.get(BlockID.AIR),false,false);
                    getServer().getScheduler().scheduleDelayedTask(this, () -> { try {
                        check(api.get(world.getFolderName(),ir.id()).isEmpty(), "owner break did not remove claim");
                        Block iron2 = Block.get(BlockID.IRON_BLOCK); iron2.x=x; iron2.y=y; iron2.z=z; iron2.setLevel(world);
                        Block empty2 = world.getBlock(x,y,z);
                        var ip2 = new BlockPlaceEvent(player,iron2,empty2,empty2,Item.get(BlockID.IRON_BLOCK));
                        getServer().getPluginManager().callEvent(ip2);
                        check(!ip2.isCancelled() && world.setBlock(x,y,z,Block.get(BlockID.IRON_BLOCK),false,false), "iron re-placement");
                        var ir2 = api.at(world.getFolderName(),x,y,z).stream().filter(r -> r.textFlags().containsKey("blockclaim.version")).findFirst().orElseThrow();
                        getServer().getPluginManager().callEvent(new EntityExplodeEvent(tnt,p,new ArrayList<>(),100));
                        getServer().getScheduler().scheduleDelayedTask(this, () -> { try {
                            check(api.get(world.getFolderName(),ir2.id()).isEmpty() && world.getBlock(x,y,z).isAir(), "zero-durability claim not destroyed by first explosion");
                            Block pending = Block.get(BlockID.GOLD_BLOCK); pending.x=x; pending.y=y; pending.z=z; pending.setLevel(world);
                            Block empty3 = world.getBlock(x,y,z);
                            var cancelledPlace = new BlockPlaceEvent(player,pending,empty3,empty3,Item.get(BlockID.GOLD_BLOCK));
                            getServer().getPluginManager().callEvent(cancelledPlace);
                            check(!cancelledPlace.isCancelled(), "gold placement rejected");
                            cancelledPlace.setCancelled();
                            getServer().getScheduler().scheduleDelayedTask(this, () -> { try {
                                check(api.at(world.getFolderName(),x,y,z).isEmpty(), "cancelled placement left phantom region");
                                getLogger().info("CLAIM_SMOKE_PASSED");
                            } catch(Throwable e) { fail(e); } }, 4);
                        } catch(Throwable e) { fail(e); } }, 4);
                    } catch(Throwable e) { fail(e); } }, 4);
                } catch(Throwable e) { fail(e); } }, 4);
            } catch(Throwable e) { fail(e); } }, 4);
        } catch(Throwable e) { fail(e); } }, 4);
    }
}
