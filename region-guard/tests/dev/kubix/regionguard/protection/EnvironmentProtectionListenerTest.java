package dev.kubix.regionguard.protection;

import dev.kubix.regionguard.core.*;
import org.powernukkitx.Player;
import org.powernukkitx.block.*;
import org.powernukkitx.entity.effect.EffectType;
import org.powernukkitx.entity.item.EntityItem;
import org.powernukkitx.entity.item.EntityTnt;
import org.powernukkitx.event.block.*;
import org.powernukkitx.event.entity.*;
import org.powernukkitx.level.Level;
import org.powernukkitx.level.Position;
import org.powernukkitx.level.format.LevelProviderFactory;
import org.powernukkitx.math.BlockFace;
import org.powernukkitx.nbt.tag.CompoundTag;
import java.util.*;

/** Tests real PNX event objects with allocated stand-ins, not a live Bedrock connection. */
public final class EnvironmentProtectionListenerTest {
    public static class TestPlayer extends Player {
        public TestPlayer() { super(null, null); }
        @Override public boolean hasEffect(EffectType type) { return false; }
    }
    public static class TestLevel extends Level {
        public TestLevel() { super(null,"","",0,(LevelProviderFactory)null,null); }
        @Override public String getFolderName() { return "world"; }
    }
    /** Entity stand-in with a safe hasEffect (instances come from unsafe, no ctor runs). */
    public static class TestMob extends EntityTnt {
        public TestMob() { super(null, null); }
        @Override public boolean hasEffect(EffectType type) { return false; }
    }
    private static sun.misc.Unsafe unsafe;
    private static <T extends Position> T at(Class<T> type, Level level, int x, int y, int z) throws Exception {
        T pos = type.cast(unsafe.allocateInstance(type)); pos.x=x; pos.y=y; pos.z=z; pos.setLevel(level); return pos;
    }
    private static void check(boolean ok, String why) { if (!ok) throw new AssertionError(why); }
    private static Region withFlags(Region r, Map<String,FlagValue> flags) {
        return r.copy(r.minX(),r.minY(),r.minZ(),r.maxX(),r.maxY(),r.maxZ(),r.priority(),r.parent(),r.owners(),r.members(),flags,r.textFlags());
    }
    public static void main(String[] args) throws Exception {
        var f=sun.misc.Unsafe.class.getDeclaredField("theUnsafe"); f.setAccessible(true); unsafe=(sun.misc.Unsafe)f.get(null);
        var level=(Level)unsafe.allocateInstance(TestLevel.class);
        var protectedBlock=at(BlockStone.class,level,0,10,0); var outside=at(BlockStone.class,level,15,10,0);
        var liquid=at(BlockFlowingWater.class,level,15,10,0); var piston=at(BlockPiston.class,level,20,10,0);
        var player=at(TestPlayer.class,level,0,10,0); var attacker=at(TestPlayer.class,level,15,10,0);
        var tnt=(EntityTnt)unsafe.allocateInstance(EntityTnt.class);
        var manager=new ChunkRegionManager(); var r=Region.cuboid("world","r",-5,0,-5,5,20,5); manager.put(r);
        var l=new EnvironmentProtectionListener(manager,new RegionPolicy(manager));
        var flow=new LiquidFlowEvent(protectedBlock,liquid,0); l.onFlow(flow); check(flow.isCancelled(),"protected liquid");
        flow=new LiquidFlowEvent(outside,liquid,0); l.onFlow(flow); check(!flow.isCancelled(),"outside liquid");
        var burn=new BlockBurnEvent(protectedBlock); l.onBurn(burn); check(burn.isCancelled(),"protected burn");
        var ignite=new BlockIgniteEvent(protectedBlock,outside,null,BlockIgniteEvent.BlockIgniteCause.LAVA); l.onIgnite(ignite); check(ignite.isCancelled(),"lava ignition");
        var move=new BlockPistonEvent(piston,BlockFace.WEST,List.of(at(BlockStone.class,level,6,10,0)),List.of(),true);
        l.onPiston(move); check(move.isCancelled(),"piston destination");
        var explosion=new EntityExplodeEvent(tnt,new Position(15,10,0,level),new ArrayList<>(List.of(protectedBlock,outside)),100);
        explosion.setIgnitions(new LinkedHashSet<>(List.of(protectedBlock,outside))); l.onEntityExplosion(explosion);
        check(!explosion.isCancelled() && explosion.getBlockList().equals(List.of(outside)) && explosion.getIgnitions().equals(Set.of(outside)),"explosion filters protected blocks");
        var inside=new EntityExplodeEvent(tnt,new Position(0,10,0,level),new ArrayList<>(),100); l.onEntityExplosion(inside); check(inside.isCancelled(),"explosion source inside");
        manager.put(withFlags(r,Map.of("pvp",FlagValue.DENY,"invincible",FlagValue.ALLOW,"water-flow",FlagValue.ALLOW,"mob-spawning",FlagValue.DENY)));
        flow=new LiquidFlowEvent(protectedBlock,liquid,0); l.onFlow(flow); check(!flow.isCancelled(),"explicit flow allow");
        var damage=new EntityDamageEvent(player,EntityDamageEvent.DamageCause.VOID,5); l.onDamage(damage); check(damage.isCancelled(),"invincible");
        var spawn=new CreatureSpawnEvent(1,new Position(0,10,0,level),new CompoundTag(),CreatureSpawnEvent.SpawnReason.SPAWNER);
        l.onSpawn(spawn); check(spawn.isCancelled(),"spawn deny");
        manager.put(withFlags(r,Map.of("pvp",FlagValue.DENY)));
        var pvp=new EntityDamageByChildEntityEvent(attacker,attacker,player,EntityDamageEvent.DamageCause.PROJECTILE,5);
        l.onDamage(pvp); check(pvp.isCancelled(),"child entity PvP");
        // mob-damage: players may not harm non-player entities where denied
        var mob=(TestMob)unsafe.allocateInstance(TestMob.class);
        mob.x=0; mob.y=10; mob.z=0; mob.setLevel(level);
        manager.put(withFlags(r,Map.of("mob-damage",FlagValue.DENY)));
        var mobHit=new EntityDamageByEntityEvent(attacker,mob,EntityDamageEvent.DamageCause.ENTITY_ATTACK,5);
        l.onDamage(mobHit); check(mobHit.isCancelled(),"mob-damage deny");
        manager.put(withFlags(r,Map.of("mob-damage",FlagValue.ALLOW)));
        mobHit=new EntityDamageByEntityEvent(attacker,mob,EntityDamageEvent.DamageCause.ENTITY_ATTACK,5);
        l.onDamage(mobHit); check(!mobHit.isCancelled(),"mob-damage allow");
        var mobOut=(TestMob)unsafe.allocateInstance(TestMob.class);
        mobOut.x=15; mobOut.y=10; mobOut.z=0; mobOut.setLevel(level);
        manager.put(withFlags(r,Map.of()));
        mobHit=new EntityDamageByEntityEvent(attacker,mobOut,EntityDamageEvent.DamageCause.ENTITY_ATTACK,5);
        l.onDamage(mobHit); check(!mobHit.isCancelled(),"mob-damage default allow");
        // lighter: flint & steel ignition inside a protected region is denied unless allowed
        manager.put(withFlags(r,Map.of()));
        ignite=new BlockIgniteEvent(protectedBlock,outside,null,BlockIgniteEvent.BlockIgniteCause.FLINT_AND_STEEL);
        l.onIgnite(ignite); check(ignite.isCancelled(),"lighter deny inside");
        ignite=new BlockIgniteEvent(outside,protectedBlock,null,BlockIgniteEvent.BlockIgniteCause.FLINT_AND_STEEL);
        l.onIgnite(ignite); check(!ignite.isCancelled(),"lighter outside");
        manager.put(withFlags(r,Map.of("lighter",FlagValue.ALLOW)));
        ignite=new BlockIgniteEvent(protectedBlock,outside,null,BlockIgniteEvent.BlockIgniteCause.FLINT_AND_STEEL);
        l.onIgnite(ignite); check(!ignite.isCancelled(),"lighter explicit allow");
        // other-explosion: sources that are neither creeper nor TNT (beds, ghast fireballs)
        var other=(EntityItem)unsafe.allocateInstance(EntityItem.class);
        manager.put(withFlags(r,Map.of()));
        var bedBoom=new EntityExplodeEvent(other,new Position(0,10,0,level),new ArrayList<>(),100);
        l.onEntityExplosion(bedBoom); check(bedBoom.isCancelled(),"other-explosion source inside");
        manager.put(withFlags(r,Map.of("other-explosion",FlagValue.ALLOW)));
        bedBoom=new EntityExplodeEvent(other,new Position(0,10,0,level),new ArrayList<>(),100);
        l.onEntityExplosion(bedBoom); check(!bedBoom.isCancelled(),"other-explosion explicit allow");
        // piston-move: denied by default, allowed when the region says so
        manager.put(withFlags(r,Map.of("piston-move",FlagValue.ALLOW)));
        move=new BlockPistonEvent(piston,BlockFace.WEST,List.of(at(BlockStone.class,level,6,10,0)),List.of(),true);
        l.onPiston(move); check(!move.isCancelled(),"piston-move explicit allow");
        System.out.println("EnvironmentProtectionListener tests passed");
    }
}
