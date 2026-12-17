package dev.kubix.regionguard.core;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.BooleanSupplier;

/** Public mutation facade: schedules a snapshot for each successful write. */
public final class PersistentRegionManager implements RegionManager {
    private final RegionManager delegate;
    private final BooleanSupplier active;
    private final Runnable save;
    public PersistentRegionManager(RegionManager delegate, BooleanSupplier active, Runnable save) {
        this.delegate=Objects.requireNonNull(delegate); this.active=Objects.requireNonNull(active); this.save=Objects.requireNonNull(save);
    }
    private void requireActive() { if (!active.getAsBoolean()) throw new IllegalStateException("RegionGuard is not active"); }
    private void schedule() {
        try { save.run(); }
        catch (RuntimeException failure) { throw new IllegalStateException("Region was changed in memory, but its save could not be scheduled",failure); }
    }
    @Override public void put(Region region) {
        synchronized (delegate) { requireActive(); delegate.put(region); schedule(); }
    }
    @Override public boolean putIfVacant(Region candidate) {
        Objects.requireNonNull(candidate);
        synchronized (delegate) {
            requireActive();
            if (delegate.get(candidate.world(), candidate.id()).isPresent()) return false;
            for (Region other : delegate.snapshot()) {
                if (other.world().equals(candidate.world())
                        && candidate.minX() <= other.maxX() && candidate.maxX() >= other.minX()
                        && candidate.minY() <= other.maxY() && candidate.maxY() >= other.minY()
                        && candidate.minZ() <= other.maxZ() && candidate.maxZ() >= other.minZ()) return false;
            }
            delegate.put(candidate);
            schedule();
            return true;
        }
    }
    @Override public BlockClaim.Hit hitBlockClaim(String world, String id, long nowMillis, long recoveryIntervalMillis) {
        synchronized (delegate) {
            requireActive();
            Region region = delegate.get(world, id).orElseThrow(() -> new IllegalArgumentException("claim not found"));
            BlockClaim claim = BlockClaim.fromRegion(region);
            BlockClaim.Hit result = claim.hit(nowMillis, recoveryIntervalMillis);
            // At zero durability the caller must first destroy the physical block,
            // then remove the region; retaining the region on a failed world write
            // fails closed instead of silently exposing the area.
            if (!result.destroyed() && !result.claim().equals(claim)) {
                delegate.put(result.claim().updateRegion(region));
                schedule();
            }
            return result;
        }
    }
    @Override public boolean removeBlockClaim(String world, String id, java.util.UUID owner) {
        synchronized (delegate) {
            requireActive();
            Region region = delegate.get(world, id).orElse(null);
            if (region == null || owner == null) return false;
            BlockClaim claim = BlockClaim.fromRegion(region);
            if (!owner.equals(claim.owner())) return false;
            if (!delegate.remove(world, id)) return false;
            schedule();
            return true;
        }
    }
    @Override public boolean remove(String world, String id) {
        synchronized (delegate) {
            requireActive(); boolean removed=delegate.remove(world,id);
            if (removed) schedule();
            return removed;
        }
    }
    @Override public Optional<Region> get(String world,String id) { return delegate.get(world,id); }
    @Override public List<Region> snapshot() { return delegate.snapshot(); }
    @Override public List<Region> at(String world,int x,int y,int z) { return delegate.at(world,x,y,z); }
    @Override public Optional<FlagValue> resolveFlag(String world,int x,int y,int z,String flag) {
        return delegate.resolveFlag(world,x,y,z,flag);
    }
}
