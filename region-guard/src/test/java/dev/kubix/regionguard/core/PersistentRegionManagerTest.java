package dev.kubix.regionguard.core;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

public class PersistentRegionManagerTest {
    static void check(boolean value,String reason) { if (!value) throw new AssertionError(reason); }
    public static void main(String[] args) {
        var inner=new ChunkRegionManager(); var active=new AtomicBoolean(); var saves=new AtomicInteger();
        var manager=new PersistentRegionManager(inner,active::get,saves::incrementAndGet);
        var r=Region.cuboid("w","r",0,0,0,1,1,1);
        try { manager.put(r); throw new AssertionError("inactive write"); } catch (IllegalStateException expected) { }
        check(inner.snapshot().isEmpty(),"inactive write must not mutate");
        active.set(true); manager.put(r); check(saves.get()==1 && manager.get("w","r").isPresent(),"put schedules save");
        check(!manager.remove("w","missing") && saves.get()==1,"missing removal does not save");
        check(manager.remove("w","r") && saves.get()==2,"remove schedules save");
        var failing=new PersistentRegionManager(inner,active::get,()-> { throw new IllegalStateException("scheduler stopped"); });
        try { failing.put(r); throw new AssertionError("scheduling failure"); }
        catch (IllegalStateException expected) { check(expected.getMessage().contains("changed in memory"),"error explains mutation"); }
        check(inner.get("w","r").isPresent(),"failed scheduling still changes memory");
        active.set(false);
        try { manager.remove("w","r"); throw new AssertionError("inactive remove"); } catch (IllegalStateException expected) { }
        check(inner.get("w","r").isPresent(),"inactive remove must not mutate");
        System.out.println("PersistentRegionManager tests passed");
    }
}
