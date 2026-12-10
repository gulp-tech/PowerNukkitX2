package dev.kubix.regionguard.storage;

import dev.kubix.regionguard.core.Region;
import java.io.IOException;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

/** Serializes writes and skips stale queued snapshots, including after a shutdown flush. */
public final class OrderedRegionWriter {
    public record Snapshot(long revision, List<Region> regions) {
        public Snapshot { regions = List.copyOf(regions); }
    }
    private final RegionFile file;
    private final AtomicLong next = new AtomicLong();
    private long latestAttempted;
    public OrderedRegionWriter(RegionFile file) { this.file = file; }
    public Snapshot capture(List<Region> regions) { return new Snapshot(next.incrementAndGet(), regions); }
    /** May block on disk; invoke asynchronously except for the final shutdown flush. */
    public synchronized boolean write(Snapshot snapshot) throws IOException {
        if (snapshot.revision() <= latestAttempted) return false;
        // A failed newer write must not permit an older queued snapshot to replace it.
        latestAttempted = snapshot.revision();
        file.save(snapshot.regions());
        return true;
    }
}
