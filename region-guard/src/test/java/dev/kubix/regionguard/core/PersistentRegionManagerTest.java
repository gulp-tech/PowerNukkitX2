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
        var backing = new ChunkRegionManager();
        var count = new AtomicInteger();
        var guarded = new PersistentRegionManager(backing, () -> true, count::incrementAndGet);
        check(guarded.putIfVacant(Region.cuboid("w", "original", 0, 0, 0, 10, 10, 10)), "initial creation");
        check(!guarded.putIfVacant(Region.cuboid("w", "touching", 10, 10, 10, 20, 20, 20)), "inclusive corner overlap");
        check(!guarded.putIfVacant(Region.cuboid("w", "contains", -1, -1, -1, 11, 11, 11)), "enclosing region overlap");
        check(!guarded.putIfVacant(Region.cuboid("w", "original", 100, 100, 100, 101, 101, 101)), "duplicate id");
        check(guarded.putIfVacant(Region.cuboid("w", "adjacent", 11, 0, 0, 12, 10, 10)), "adjacent is allowed");
        check(guarded.putIfVacant(Region.cuboid("other", "separate", 0, 0, 0, 10, 10, 10)), "separate world");
        check(count.get() == 3, "only successful creations schedule saves");
        var racing = new PersistentRegionManager(new ChunkRegionManager(), () -> true, () -> {});
        var start = new java.util.concurrent.CountDownLatch(1);
        var done = new java.util.concurrent.CountDownLatch(2);
        var wins = new AtomicInteger();
        for (int i = 0; i < 2; i++) {
            final int n = i;
            new Thread(() -> {
                try {
                    start.await();
                    if (racing.putIfVacant(Region.cuboid("w", "r" + n, 0, 0, 0, 10, 10, 10))) wins.incrementAndGet();
                } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
                finally { done.countDown(); }
            }).start();
        }
        start.countDown();
        try { done.await(); } catch (InterruptedException e) { throw new AssertionError(e); }
        check(wins.get() == 1 && racing.snapshot().size() == 1, "concurrent overlapping creations have one winner");
        System.out.println("PersistentRegionManager tests passed");
    }
}
