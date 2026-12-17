package dev.kubix.regionguard.core;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class BlockClaimTest {
    static void check(boolean b, String why) { if (!b) throw new AssertionError(why); }
    public static void main(String[] args) {
        UUID owner = UUID.fromString("aaaa0000-0000-0000-0000-000000000001");
        long hour = 3_600_000;
        BlockClaim c = new BlockClaim("world", "claim1", 10, 2, -20, 5, owner, "netherite", 3, 3, 0);
        Region r = c.toRegion(-2, 100);
        check(r.minX() == 5 && r.maxX() == 15 && r.minZ() == -25 && r.maxZ() == -15, "radius on x/z");
        check(r.minY() == -2 && r.maxY() == 7, "height clamped");
        check(c.equals(BlockClaim.fromRegion(r)), "metadata roundtrip");
        BlockClaim.Hit h = c.hit(1000, hour);
        check(!h.destroyed() && h.claim().durability() == 2 && h.claim().nextRecoveryMillis() == hour + 1000, "first hit");
        c = h.claim().hit(2000, hour).claim().hit(3000, hour).claim();
        check(c.durability() == 0 && c.nextRecoveryMillis() == hour + 1000, "three hits");
        check(c.hit(4000, hour).destroyed(), "fourth hit destroys");
        check(c.recover(hour + 999, hour).durability() == 0, "not early");
        check(c.recover(hour + 1000, hour).durability() == 1, "one hour");
        check(c.recover(2 * hour + 1000, hour).durability() == 2, "two hours");
        check(c.recover(10 * hour, hour).durability() == 3 && c.recover(10 * hour, hour).nextRecoveryMillis() == 0, "cap");
        BlockClaim zero = new BlockClaim("world", "zero", 0, 0, 0, 0, owner, "iron", 0, 0, 0);
        check(zero.hit(1, hour).destroyed(), "zero breaks immediately");
        Region withFlags = r.copy(r.minX(), r.minY(), r.minZ(), r.maxX(), r.maxY(), r.maxZ(),
                5, null, Set.of(owner), Set.of(UUID.randomUUID()), Map.of("pvp", FlagValue.DENY), r.textFlags());
        Region updated = c.updateRegion(withFlags);
        check(updated.priority() == 5 && updated.members().equals(withFlags.members()) && updated.flags().equals(withFlags.flags()), "preserve flags and members");
        check(BlockClaim.fromRegion(updated).equals(c), "durability persisted");
        try { c.recover(0, 0); throw new AssertionError("zero interval"); } catch (IllegalArgumentException expected) { }
        try { new BlockClaim("w", "id", Integer.MAX_VALUE, 0, 0, 1, owner, "iron", 0, 0, 0).toRegion(-64, 319); throw new AssertionError("overflow"); }
        catch (ArithmeticException expected) { }
        var backing = new ChunkRegionManager();
        var saves = new java.util.concurrent.atomic.AtomicInteger();
        var manager = new PersistentRegionManager(backing, () -> true, saves::incrementAndGet);
        BlockClaim owned = new BlockClaim("w", "managed", 0, 0, 0, 5, owner, "diamond", 1, 1, 0);
        check(manager.putIfVacant(owned.toRegion(-64, 319)), "create managed claim");
        check(!manager.removeBlockClaim("w", "managed", UUID.randomUUID()), "non-owner cannot remove");
        check(!manager.hitBlockClaim("w", "managed", 10, hour).destroyed(), "hit saved");
        check(BlockClaim.fromRegion(manager.get("w", "managed").orElseThrow()).durability() == 0, "hit persists");
        check(manager.hitBlockClaim("w", "managed", 20, hour).destroyed(), "next hit destroys");
        check(manager.get("w", "managed").isPresent(), "keep protection until block write succeeds");
        check(manager.removeBlockClaim("w", "managed", owner), "remove after physical block is gone");
        check(manager.get("w", "managed").isEmpty() && saves.get() == 3, "removal persists");
        System.out.println("BlockClaim tests passed");
    }
}
