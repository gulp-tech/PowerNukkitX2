package dev.kubix.regionguard.storage;

import dev.kubix.regionguard.core.RegionManager;
import org.powernukkitx.plugin.Plugin;
import org.powernukkitx.scheduler.AsyncTask;
import java.io.IOException;
import java.util.Objects;
import java.util.function.Consumer;

/** Queued snapshots with monotonic revisions; no PNX world objects cross into workers. */
public final class PnxRegionSaver {
    private final Plugin plugin;
    private final RegionManager regions;
    private final OrderedRegionWriter writer;
    private final Consumer<Exception> onError;
    public PnxRegionSaver(Plugin plugin, RegionManager regions, OrderedRegionWriter writer, Consumer<Exception> onError) {
        this.plugin = Objects.requireNonNull(plugin); this.regions = Objects.requireNonNull(regions);
        this.writer = Objects.requireNonNull(writer); this.onError = Objects.requireNonNull(onError);
    }
    private OrderedRegionWriter.Snapshot capture() {
        synchronized (regions) { return writer.capture(regions.snapshot()); }
    }
    public void saveAsync() {
        var snapshot = capture();
        plugin.getServer().getScheduler().scheduleAsyncTask(plugin, new AsyncTask() {
            @Override public void onRun() {
                try { writer.write(snapshot); } catch (Exception error) { onError.accept(error); }
            }
        });
    }
    /** The latest snapshot is persisted synchronously; older queued tasks cannot overwrite it. */
    public void flush() throws IOException { writer.write(capture()); }
}
