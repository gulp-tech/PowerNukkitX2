package fr.fastedit.edit;

import org.cloudburstmc.math.vector.Vector3i;
import org.cloudburstmc.protocol.bedrock.data.ActorBlockSyncMessageId;
import org.cloudburstmc.protocol.bedrock.data.BlockChangeEntry;
import org.cloudburstmc.protocol.bedrock.packet.UpdateBlockPacket;
import org.cloudburstmc.protocol.bedrock.packet.UpdateSubChunkBlocksPacket;
import org.powernukkitx.Player;
import org.powernukkitx.Server;
import org.powernukkitx.block.BlockAir;
import org.powernukkitx.block.BlockState;
import org.powernukkitx.level.Level;
import org.powernukkitx.level.format.IChunk;
import org.powernukkitx.math.BlockVector3;
import org.powernukkitx.plugin.Plugin;
import org.powernukkitx.utils.RuntimeBlockDefinition;
import fr.fastedit.FastEdit;
import fr.fastedit.math.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

public class EditEngine {

    public static final int BLOCKS_PER_TICK = 40_000;

    /**
     * NEIGHBORS|NETWORK — what the old {@code UpdateBlockPacket.FLAG_ALL} int
     * meant. PNX 3 exposes the flags as an enum set, but the per-entry field in
     * {@link BlockChangeEntry} is still the raw protocol bitmask.
     */
    private static final int UPDATE_FLAGS_ALL =
        (1 << UpdateBlockPacket.Flag.NEIGHBORS.ordinal())
        | (1 << UpdateBlockPacket.Flag.NETWORK.ordinal());

    /** Interned air state — layer 1 is compared by identity against it. */
    private static final BlockState AIR = BlockAir.STATE;

    /** Blocks materialised per streaming segment (one undo step each). */
    public static final int SEGMENT_BLOCKS = 100_000;
    /** Max segments queued-but-not-applied → bounds peak memory under load. */
    public static final int MAX_PENDING_SEGMENTS = 8;

    /** Plans the next slice of a large edit; lets huge edits run in bounded memory. */
    public interface Segmenter {
        /** Plan up to {@code maxBlocks} into {@code s}. Return true if more remain. */
        boolean fill(EditSession s, int maxBlocks) throws Exception;
    }

    private static EditEngine INSTANCE;
    public static EditEngine get() { return INSTANCE; }

    public static void boot(Plugin plugin) {
        if (INSTANCE != null) return;
        INSTANCE = new EditEngine(plugin);
        plugin.getServer().getScheduler().scheduleRepeatingTask(plugin, INSTANCE::tick, 1);
    }

    private final Plugin plugin;
    private final EditProtection protection = new EditProtection();

    public EditProtection protection() { return protection; }
    private final ExecutorService planners =
        Executors.newThreadPerTaskExecutor(Thread.ofVirtual().name("fastedit-plan-", 0).factory());
    private final Deque<PendingJob> queue = new ArrayDeque<>();

    private EditEngine(Plugin plugin) { this.plugin = plugin; }

    public void submit(Level level, Consumer<EditSession> planner, Consumer<Integer> onDone,
                       Consumer<Throwable> onError, UndoBuffer undoSink) {
        submit(null, level, planner, onDone, onError, undoSink);
    }

    public void submit(UUID actor, Level level,
                       Consumer<EditSession> planner,
                       Consumer<Integer> onDone,
                       Consumer<Throwable> onError,
                       UndoBuffer undoSink) {
        EditSession session = new EditSession(level, 0, actor);
        planners.execute(() -> {
            try {
                planner.accept(session);
                int max = FastEdit.maxBlocksPerOperation();
                if (max > 0 && session.size() > max) {
                    final int planned = session.size();
                    Server.getInstance().getScheduler().scheduleTask(plugin, () -> {
                        if (onError != null) onError.accept(new IllegalStateException(
                            "edit too large: " + planned + " blocks exceeds max-blocks-per-operation ("
                                + max + ") — shrink the selection or split the edit"));
                    });
                    return;
                }
                long cap = safeBlockCap();
                if (session.size() > cap) {
                    Server.getInstance().getScheduler().scheduleTask(plugin, () -> {
                        if (onError != null) onError.accept(new IllegalStateException(
                            "edit too large for free memory (" + session.size()
                            + " blocks, ~" + cap + " safe right now) — split it or //paste "
                            + "which streams big edits automatically"));
                    });
                    return;
                }
                String rejection = validateForWrite(session);
                if (rejection != null) {
                    plugin.getLogger().warning("[FastEdit] " + rejection);
                    Server.getInstance().getScheduler().scheduleTask(plugin, () -> {
                        if (onError != null) onError.accept(new IllegalStateException(rejection));
                    });
                    return;
                }
                synchronized (queue) {
                    queue.addLast(new PendingJob(session, onDone, onError, undoSink));
                }
            } catch (Throwable t) {
                plugin.getLogger().error("[FastEdit] edit planning failed", t);
                Server.getInstance().getScheduler().scheduleTask(plugin,
                    () -> { if (onError != null) onError.accept(t); });
            }
        });
    }

    /**
     * Largest single non-streaming edit that comfortably fits in free heap right
     * now (~96 B/change incl. undo retention, using ≤35 % of free memory). Never
     * below 2M so normal selections always pass.
     */
    public static long safeBlockCap() {
        Runtime r = Runtime.getRuntime();
        long free = r.maxMemory() - (r.totalMemory() - r.freeMemory());
        long cap = (long) (free * 0.35 / 96);
        return Math.max(cap, 2_000_000L);
    }

    /**
     * Advisory async pre-flight that mirrors the write-time order (filter → Y
     * range → protection): one denial anywhere rejects the whole edit BEFORE
     * anything is queued, so a partially protected selection never applies
     * half-way. Runs on a planner thread; the write-time check in
     * {@link #tickInner()} stays authoritative for races.
     *
     * @return null when the edit may proceed, otherwise the rejection message
     */
    private String validateForWrite(EditSession s) {
        Level lvl = s.level();
        var filter = s.filter();
        int denied = 0;
        Vec3 first = null;
        for (BlockChange c : s.changes()) {
            if (c.target == null) continue;
            if (filter != null && !filter.test(lvl, c.pos)) continue;
            if (!lvl.isYInRange(c.pos.y())) continue;
            if (!protection.mayEdit(s.actor(), lvl, c.pos)) {
                denied++;
                if (first == null) first = c.pos;
            }
        }
        if (denied > 0) {
            return "edit rejected: " + denied + " block(s) denied by edit protection (first at "
                + first.x() + "," + first.y() + "," + first.z() + ") — nothing was changed";
        }
        return null;
    }

    /**
     * Applies an edit of <em>any</em> size without OOM: the {@link Segmenter} is
     * pumped for {@link #SEGMENT_BLOCKS}-sized slices, each queued as its own job
     * (one undo step), with back-pressure so at most {@link #MAX_PENDING_SEGMENTS}
     * segments are in flight. Peak memory is bounded no matter the total volume.
     */
    public void submitStreaming(Level level, Segmenter seg,
                                Consumer<Long> onDone, Consumer<Throwable> onError,
                                UndoBuffer undoSink) {
        submitStreaming(null, level, seg, onDone, onError, undoSink);
    }

    public void submitStreaming(UUID actor, Level level, Segmenter seg,
                                Consumer<Long> onDone, Consumer<Throwable> onError,
                                UndoBuffer undoSink) {
        planners.execute(() -> {
            final AtomicInteger outstanding = new AtomicInteger();
            final AtomicBoolean failed = new AtomicBoolean();
            final AtomicReference<Throwable> abortCause = new AtomicReference<>();
            final long txn = UndoBuffer.nextTxn();
            final Set<Long> touched = ConcurrentHashMap.newKeySet();
            // Lazily created on the main thread by the first tick; shared by
            // every segment so the pins live until the single final finalize.
            final ChunkPin[] pin = new ChunkPin[1];
            // Blocks actually written, not planned: a filtered edit (//paste
            // -onlyair) skips positions at write time, so counting plans here
            // would report blocks it never placed.
            final AtomicLong written = new AtomicLong();
            try {
                boolean more = true;
                while (more) {
                    EditSession s = new EditSession(level, Math.min(SEGMENT_BLOCKS, 1 << 16), actor);
                    more = seg.fill(s, SEGMENT_BLOCKS);
                    if (s.size() == 0) continue;
                    while (outstanding.get() >= MAX_PENDING_SEGMENTS && !failed.get()) Thread.sleep(4);
                    if (failed.get()) break;
                    // Segment pre-flight: a denial stops the stream BEFORE this
                    // segment is queued. Earlier segments already applied keep
                    // their own undo entries (streaming is segment-atomic).
                    String rejection = validateForWrite(s);
                    if (rejection != null) {
                        failed.set(true);
                        abortCause.compareAndSet(null, new IllegalStateException("streaming " + rejection));
                        break;
                    }
                    outstanding.incrementAndGet();
                    // Add before the decrement: the wait below keys off
                    // `outstanding`, so the count must already be in.
                    Consumer<Integer> segDone = n -> {
                        written.addAndGet(n);
                        outstanding.decrementAndGet();
                    };
                    // Exactly one of segDone/segFailed fires per segment.
                    Consumer<Throwable> segFailed = t -> {
                        failed.set(true);
                        abortCause.compareAndSet(null, t);
                        outstanding.decrementAndGet();
                    };
                    synchronized (queue) {
                        queue.addLast(new PendingJob(s, segDone, segFailed, undoSink, txn, touched, false, pin));
                    }
                }
                while (outstanding.get() > 0) Thread.sleep(8);
                Throwable cause = abortCause.get();
                if (cause == null && failed.get()) cause = new IllegalStateException("streaming edit failed");
                if (cause != null) {
                    final Throwable report = cause;
                    final long partial = written.get();
                    Server.getInstance().getScheduler().scheduleTask(plugin, () -> {
                        finalizeChunks(level, touched, pin[0]);  // still unpin what we touched
                        if (onError != null) onError.accept(new IllegalStateException(
                            report.getMessage() + " — " + partial
                                + " block(s) from earlier segments were applied; //undo reverts them"));
                    });
                    return;
                }
                final long applied = written.get();
                Server.getInstance().getScheduler().scheduleTask(plugin, () -> {
                    finalizeChunks(level, touched, pin[0]);  // persist+relight+resend once
                    if (onDone != null) onDone.accept(applied);
                });
            } catch (Throwable t) {
                failed.set(true);
                abortCause.compareAndSet(null, t);
                plugin.getLogger().error("[FastEdit] streaming edit failed", t);
                // Drain in-flight segments before unpinning, else the pins
                // lapse while they are still writing.
                try { while (outstanding.get() > 0) Thread.sleep(8); }
                catch (InterruptedException ignored) { Thread.currentThread().interrupt(); }
                final Throwable report = abortCause.get() != null ? abortCause.get() : t;
                final long partial = written.get();
                Server.getInstance().getScheduler().scheduleTask(plugin, () -> {
                    finalizeChunks(level, touched, pin[0]);  // still unpin what we touched
                    if (onError != null) onError.accept(new IllegalStateException(
                        report.getMessage() + (partial > 0
                            ? " — " + partial + " block(s) from earlier segments were applied; //undo reverts them"
                            : "")));
                });
            }
        });
    }

    public void apply(EditSession session, UndoBuffer undoSink, Consumer<Integer> onDone) {
        apply(session, undoSink, onDone, null);
    }

    public void apply(EditSession session, UndoBuffer undoSink, Consumer<Integer> onDone,
                      Consumer<Throwable> onError) {
        synchronized (queue) {
            queue.addLast(new PendingJob(session, onDone, onError, undoSink));
        }
    }

    public void replay(Level level, List<BlockChange> changes, boolean forward, Consumer<Integer> onDone) {
        replay(null, level, changes, forward, onDone, null);
    }

    public void replay(UUID actor, Level level, List<BlockChange> changes, boolean forward,
                       Consumer<Integer> onDone, Consumer<Throwable> onError) {
        EditSession s = new EditSession(level, changes.size(), actor);
        for (BlockChange c : changes) {
            BlockState target = forward ? c.target : c.previous;
            if (target == null) continue;
            // undo restores the layer 1 we overwrote (every edit records it, since every
            // edit now writes layer 1); redo replays what the edit asked for, null
            // meaning "clear", exactly as on the first pass.
            BlockState l1 = forward ? c.layer1 : (c.prevLayer1 != null ? c.prevLayer1 : AIR);
            s.plan(c.pos, target, l1);
        }
        apply(s, null, onDone, onError);
    }

    /**
     * Undo the newest transaction as one unit: pop the group, validate it
     * asynchronously against edit protection, then replay its entries one
     * after another. Failed validation pushes the group back untouched; a
     * replay that aborts midway returns the not-yet-applied remainder to the
     * history while already-applied parts stay on the redo side.
     * {@code onError} receives a human-readable reason (also used for
     * "nothing to undo").
     */
    public void undo(UUID actor, UndoBuffer buf, Consumer<Integer> onDone, Consumer<String> onError) {
        undoRedo(actor, buf, true, onDone, onError);
    }

    /** Redo the newest undone transaction; mirror of {@link #undo}. */
    public void redo(UUID actor, UndoBuffer buf, Consumer<Integer> onDone, Consumer<String> onError) {
        undoRedo(actor, buf, false, onDone, onError);
    }

    private void undoRedo(UUID actor, UndoBuffer buf, boolean undoSide,
                          Consumer<Integer> onDone, Consumer<String> onError) {
        String verb = undoSide ? "undo" : "redo";
        List<UndoBuffer.Entry> group = undoSide ? buf.popUndoGroup() : buf.popRedoGroup();
        if (group.isEmpty()) {
            Server.getInstance().getScheduler().scheduleTask(plugin, () -> {
                if (onError != null) onError.accept("nothing to " + verb);
            });
            return;
        }
        planners.execute(() -> {
            String problem = historyProblem(actor, group, undoSide);
            if (problem != null) {
                boolean restored = undoSide ? buf.cancelUndoPop(group) : buf.cancelRedoPop(group);
                Server.getInstance().getScheduler().scheduleTask(plugin, () -> {
                    if (onError != null) onError.accept(verb + " rejected: " + problem
                        + " — nothing was changed; history "
                        + (restored ? "kept" : "changed meanwhile and could not be restored"));
                });
                return;
            }
            Server.getInstance().getScheduler().scheduleTask(plugin,
                () -> replayGroup(actor, buf, group, 0, undoSide, 0, onDone, onError));
        });
    }

    /** Async (planner thread) check that every part of a popped group may replay. */
    private String historyProblem(UUID actor, List<UndoBuffer.Entry> group, boolean undoSide) {
        for (UndoBuffer.Entry e : group) {
            Level lvl = Server.getInstance().getLevelByName(e.levelName());
            if (lvl == null) return "world '" + e.levelName() + "' is not loaded";
            for (BlockChange c : e.changes()) {
                BlockState want = undoSide ? c.previous : c.target;
                if (want == null) continue;
                if (!lvl.isYInRange(c.pos.y())) continue;
                if (!protection.mayEdit(actor, lvl, c.pos)) {
                    return "protected block at " + c.pos.x() + "," + c.pos.y() + "," + c.pos.z();
                }
            }
        }
        return null;
    }

    /** Replay group entries sequentially; each part starts after the previous applied. */
    private void replayGroup(UUID actor, UndoBuffer buf, List<UndoBuffer.Entry> group, int index,
                             boolean undoSide, long total, Consumer<Integer> onDone, Consumer<String> onError) {
        if (index >= group.size()) {
            if (onDone != null) onDone.accept((int) total);
            return;
        }
        UndoBuffer.Entry e = group.get(index);
        Level lvl = Server.getInstance().getLevelByName(e.levelName());
        if (lvl == null) {
            failHistoryGroup(buf, group, index, undoSide, onError,
                "world '" + e.levelName() + "' is not loaded");
            return;
        }
        replay(actor, lvl, e.changes(), !undoSide,
            n -> replayGroup(actor, buf, group, index + 1, undoSide, total + n, onDone, onError),
            t -> failHistoryGroup(buf, group, index, undoSide, onError,
                t.getMessage() != null ? t.getMessage() : String.valueOf(t)));
    }

    /** Return the not-yet-applied tail of a popped group to its original side. */
    private void failHistoryGroup(UndoBuffer buf, List<UndoBuffer.Entry> group, int index,
                                  boolean undoSide, Consumer<String> onError, String why) {
        String verb = undoSide ? "undo" : "redo";
        List<UndoBuffer.Entry> remaining = group.subList(index, group.size());
        boolean restored = undoSide ? buf.cancelUndoPop(remaining) : buf.cancelRedoPop(remaining);
        Server.getInstance().getScheduler().scheduleTask(plugin, () -> {
            if (onError != null) onError.accept(verb + " failed at part " + (index + 1) + "/"
                + group.size() + ": " + why + "; " + index + " part(s) already applied stay, the rest "
                + (restored ? "remains in history" : "could not be returned to history"));
        });
    }

    private void tick() {
        try { tickInner(); }
        catch (Throwable t) {
            // Never let a poison job sit at the head and re-crash every tick.
            PendingJob bad;
            synchronized (queue) { bad = queue.pollFirst(); }
            if (bad == null) {
                plugin.getLogger().error("[FastEdit] tick crashed with an empty queue", t);
                return;
            }
            // Same contract as an abort: a crashed job must not leave half of
            // itself applied.
            String summary = rollbackWritten(bad);
            plugin.getLogger().error("[FastEdit] tick crashed — job dropped (" + summary + ")", t);
            if (bad.ownsFinalize) {
                try { finalizeChunks(bad.session.level(), bad.touched, bad.pin[0]); }
                catch (Throwable ignored) {}
            }
            if (bad.onFailed != null) {
                try { bad.onFailed.accept(t); } catch (Throwable ignored) {}
            } else if (bad.onDone != null) {
                try { bad.onDone.accept(bad.applied); } catch (Throwable ignored) {}
            }
        }
    }

    private void tickInner() {
        int budget = BLOCKS_PER_TICK;
        while (budget > 0) {
            PendingJob job;
            synchronized (queue) { job = queue.peekFirst(); }
            if (job == null) return;

            List<BlockChange> list = job.session.changes();
            int from = job.cursor;
            int to   = Math.min(from + budget, list.size());
            Level lvl = job.session.level();
            var filter = job.session.filter();

            Map<SubKey, UpdateSubChunkBlocksPacket> packets = new HashMap<>();
            int written = 0;
            int lastCx = Integer.MIN_VALUE, lastCz = Integer.MIN_VALUE;
            for (int i = from; i < to; i++) {
                BlockChange c = list.get(i);
                int x = c.pos.x(), y = c.pos.y(), z = c.pos.z();
                if (filter != null && !filter.test(lvl, c.pos)) { c.target = null; continue; }
                // Out-of-world Y (clipboard pasted near build limits) must be
                // skipped — indexing a sub-chunk past its range threw AIOOBE,
                // crashed the tick, and the job span the queue forever.
                if (!lvl.isYInRange(y)) { c.target = null; continue; }
                // Authoritative write-time check (the async pre-flight in
                // submit() is advisory). A denial aborts the WHOLE job and
                // rolls back what it wrote — edits are all-or-nothing.
                if (!protection.mayEdit(job.session.actor(), lvl, c.pos)) {
                    abortJob(job, new SecurityException(
                        "protection denied write at " + x + "," + y + "," + z));
                    return;
                }

                try {
                    int cx = x >> 4, cz = z >> 4;
                    IChunk chunk = lvl.getChunk(cx, cz, true);
                    if (chunk == null) {
                        abortJob(job, new IllegalStateException(
                            "chunk not loaded at " + x + "," + z));
                        return;
                    }

                    // Re-mark on every entry, not just the first: PNX's GC
                    // saves only hasChanged() chunks, so blocks written to a
                    // chunk evicted+reloaded by a later segment are otherwise
                    // dropped (whole bands of a big schematic vanished).
                    if (cx != lastCx || cz != lastCz) {
                        chunk.setChanged();
                        // Pin every touched chunk for the whole edit: PNX's GC
                        // serializes evicted chunks ASYNC then setChanged(false),
                        // racing our writes — a chunk evicted mid-paste and
                        // reloaded from disk came back with holes. Pinned
                        // chunks are "in use" and never enter that path.
                        if (job.touched.add(chunkKey(cx, cz))) {
                            if (job.pin[0] == null) job.pin[0] = new ChunkPin(lvl);
                            try { lvl.registerChunkLoader(job.pin[0], cx, cz, false); } catch (Throwable ignored) {}
                        }
                        lastCx = cx; lastCz = cz;
                    }

                    c.previous = chunk.getBlockState(x & 15, y, z & 15, 0);
                    c.prevLayer1 = chunk.getBlockState(x & 15, y, z & 15, 1);
                    // Ownership starts BEFORE the write so even a throwing
                    // write is covered: rollback compares the live state
                    // against c.target and only restores what it still owns.
                    c.written = true;
                    chunk.setBlockState(x & 15, y, z & 15, c.target, 0);
                    // Layer 1 always follows layer 0: a liquid left there after a //set
                    // is invisible client-side but still swimmable, so an edit that does
                    // not ask for a layer-1 block clears it instead of leaving it be.
                    BlockState wantLayer1 = c.layer1 != null ? c.layer1 : AIR;
                    boolean layer1Changed = c.prevLayer1 != wantLayer1;
                    if (layer1Changed) {
                        chunk.setBlockState(x & 15, y, z & 15, wantLayer1, 1);
                    }
                    written++;

                    SubKey key = new SubKey(x >> 4, y >> 4, z >> 4);
                    UpdateSubChunkBlocksPacket pkt = packets.computeIfAbsent(key, k -> {
                        UpdateSubChunkBlocksPacket p = new UpdateSubChunkBlocksPacket();
                        p.setSubChunkBlockPosition(Vector3i.from(k.cx << 4, k.sy << 4, k.cz << 4));
                        return p;
                    });
                    pkt.getStandardBlocks().add(new BlockChangeEntry(
                        new BlockVector3(x, y, z).toNetwork(),
                        new RuntimeBlockDefinition((int) c.target.unsignedBlockStateHash()),
                        UPDATE_FLAGS_ALL,
                        -1,
                        ActorBlockSyncMessageId.NONE));
                    // Layer 1 rides in extraBlocks: sending only standardBlocks leaves the
                    // client with the water it had there, which it no longer draws but
                    // still swims in.
                    if (layer1Changed) {
                        pkt.getExtraBlocks().add(new BlockChangeEntry(
                            new BlockVector3(x, y, z).toNetwork(),
                            new RuntimeBlockDefinition((int) wantLayer1.unsignedBlockStateHash()),
                            UPDATE_FLAGS_ALL,
                            -1,
                            ActorBlockSyncMessageId.NONE));
                    }
                } catch (Throwable perBlock) {
                    abortJob(job, new IllegalStateException(
                        "write failed at " + x + "," + y + "," + z + ": " + perBlock, perBlock));
                    return;
                }
            }

            for (var entry : packets.entrySet()) {
                SubKey k = entry.getKey();
                lvl.addChunkPacket(k.cx, k.cz, entry.getValue());
            }

            budget -= (to - from);
            job.applied += written;
            job.cursor = to;

            if (job.cursor >= list.size()) {
                synchronized (queue) { queue.pollFirst(); }
                if (job.undoSink != null && job.applied > 0) {
                    List<BlockChange> kept = new ArrayList<>(job.applied);
                    for (BlockChange c : list) if (c.target != null) kept.add(c);
                    job.undoSink.push(new UndoBuffer.Entry(lvl.getName(), kept, job.txn));
                }
                if (job.ownsFinalize) finalizeChunks(lvl, job.touched, job.pin[0]);
                if (job.onDone != null) {
                    try { job.onDone.accept(job.applied); }
                    catch (Throwable t) { plugin.getLogger().error("[FastEdit] onDone threw: " + t.getMessage()); }
                }
            }
        }
    }

    /**
     * Roll back every block this job actually wrote, compare-before-restore:
     * a position is only touched while the live state is still the one this
     * job wrote, so blocks changed elsewhere are left alone and reported.
     * Main thread. Returns a human-readable summary.
     */
    private String rollbackWritten(PendingJob job) {
        int restored = 0;
        int conflicts = 0;
        try {
            Level lvl = job.session.level();
            Map<SubKey, UpdateSubChunkBlocksPacket> packets = new HashMap<>();
            for (BlockChange c : job.session.changes()) {
                if (!c.written) continue;
                c.written = false;
                try {
                    int x = c.pos.x(), y = c.pos.y(), z = c.pos.z();
                    if (!lvl.isYInRange(y)) { conflicts++; continue; }
                    IChunk chunk = lvl.getChunk(x >> 4, z >> 4, true);
                    if (chunk == null) { conflicts++; continue; }
                    BlockState wantLayer1 = c.layer1 != null ? c.layer1 : AIR;
                    BlockState now = chunk.getBlockState(x & 15, y, z & 15, 0);
                    BlockState nowL1 = chunk.getBlockState(x & 15, y, z & 15, 1);
                    boolean layer0Owned = now != null && (now == c.target || now.equals(c.target));
                    boolean layer1Owned = nowL1 != null && (nowL1 == wantLayer1 || nowL1.equals(wantLayer1));
                    if (!layer0Owned && !layer1Owned) { conflicts++; continue; }
                    if (layer0Owned && c.previous != null) {
                        chunk.setBlockState(x & 15, y, z & 15, c.previous, 0);
                    }
                    if (layer1Owned && c.prevLayer1 != null) {
                        chunk.setBlockState(x & 15, y, z & 15, c.prevLayer1, 1);
                    }
                    chunk.setChanged();
                    SubKey key = new SubKey(x >> 4, y >> 4, z >> 4);
                    UpdateSubChunkBlocksPacket pkt = packets.computeIfAbsent(key, k -> {
                        UpdateSubChunkBlocksPacket p = new UpdateSubChunkBlocksPacket();
                        p.setSubChunkBlockPosition(Vector3i.from(k.cx << 4, k.sy << 4, k.cz << 4));
                        return p;
                    });
                    if (layer0Owned && c.previous != null) {
                        pkt.getStandardBlocks().add(entryFor(c.previous, x, y, z));
                    }
                    if (layer1Owned && c.prevLayer1 != null) {
                        pkt.getExtraBlocks().add(entryFor(c.prevLayer1, x, y, z));
                    }
                    restored++;
                } catch (Throwable perBlock) {
                    conflicts++;
                    plugin.getLogger().warning("[FastEdit] rollback failed at "
                        + c.pos.x() + "," + c.pos.y() + "," + c.pos.z() + ": " + perBlock);
                }
            }
            for (var entry : packets.entrySet()) {
                SubKey k = entry.getKey();
                lvl.addChunkPacket(k.cx, k.cz, entry.getValue());
            }
        } catch (Throwable rollback) {
            plugin.getLogger().error("[FastEdit] rollback crashed", rollback);
        }
        return "rolled back " + restored + " block(s)"
            + (conflicts > 0 ? ", " + conflicts + " left as-is (changed elsewhere or unreadable)" : "");
    }

    /**
     * Abort an in-flight job: remove it from the queue, roll back everything
     * it wrote, finalise its chunks, and report via onFailed instead of onDone.
     * The job never pushes an undo entry — an aborted edit leaves no history
     * because it left no change.
     */
    private void abortJob(PendingJob job, Throwable cause) {
        synchronized (queue) {
            if (queue.peekFirst() == job) queue.pollFirst();
            else queue.remove(job);
        }
        Level lvl = job.session.level();
        String summary = rollbackWritten(job);
        String scope = job.ownsFinalize ? "the whole edit was rolled back"
            : "this segment was rolled back";
        plugin.getLogger().warning("[FastEdit] edit aborted: " + cause + " — " + summary);
        if (job.ownsFinalize) {
            try { finalizeChunks(lvl, job.touched, job.pin[0]); }
            catch (Throwable ignored) {}
        }
        if (job.onFailed != null) {
            String causeMsg = cause.getMessage() != null ? cause.getMessage() : String.valueOf(cause);
            String msg = "edit aborted: " + causeMsg + " — " + summary + " (" + scope + ")";
            Server.getInstance().getScheduler().scheduleTask(plugin, () -> {
                try { job.onFailed.accept(new IllegalStateException(msg)); }
                catch (Throwable ignored) {}
            });
        }
    }

    private static BlockChangeEntry entryFor(BlockState state, int x, int y, int z) {
        return new BlockChangeEntry(
            new BlockVector3(x, y, z).toNetwork(),
            new RuntimeBlockDefinition((int) state.unsignedBlockStateHash()),
            UPDATE_FLAGS_ALL,
            -1,
            ActorBlockSyncMessageId.NONE);
    }

    private record SubKey(int cx, int sy, int cz) {}

    private static class PendingJob {
        final EditSession session;
        final Consumer<Integer> onDone;
        /** Fired instead of onDone when the job aborts (main thread). */
        final Consumer<Throwable> onFailed;
        final UndoBuffer undoSink;
        final long txn;
        /** Chunk keys touched by this job (shared across a streamed paste). */
        final Set<Long> touched;
        /** Whether THIS job finalises the chunks (false for streamed segments). */
        final boolean ownsFinalize;
        /** One-slot holder for the pin, lazily filled on the main thread. */
        final ChunkPin[] pin;
        int cursor;
        int applied;

        PendingJob(EditSession s, Consumer<Integer> onDone, Consumer<Throwable> onFailed, UndoBuffer undoSink) {
            this(s, onDone, onFailed, undoSink, UndoBuffer.nextTxn(), new HashSet<>(), true, new ChunkPin[1]);
        }

        PendingJob(EditSession s, Consumer<Integer> onDone, Consumer<Throwable> onFailed, UndoBuffer undoSink,
                   long txn, Set<Long> touched, boolean ownsFinalize, ChunkPin[] pin) {
            this.session = s; this.onDone = onDone; this.onFailed = onFailed; this.undoSink = undoSink;
            this.txn = txn; this.touched = touched; this.ownsFinalize = ownsFinalize;
            this.pin = pin;
        }
    }

    private static long chunkKey(int cx, int cz) {
        return ((long) cx << 32) | (cz & 0xFFFFFFFFL);
    }

    /** Persist + relight + fully resend, then unpin, every touched chunk (main thread). */
    private void finalizeChunks(Level lvl, Set<Long> touched, ChunkPin pin) {
        for (long key : touched) {
            int cx = (int) (key >> 32);
            int cz = (int) key;
            // true: reload a chunk GC-evicted before finalize so it is still
            // relit and resent (skipping null left bands stale client-side).
            IChunk c = lvl.getChunk(cx, cz, true);
            if (c != null) {
                try {
                    c.setChanged();
                    c.recalculateHeightMap();
                } catch (Throwable ignored) {}
                for (Player p : lvl.getChunkPlayers(cx, cz).values()) {
                    try { lvl.requestChunk(cx, cz, p); } catch (Throwable ignored) {}
                }
            }
            // Unpin last: setChanged() above guarantees the eventual unload
            // takes the synchronous-save path with the complete chunk.
            if (pin != null) {
                try { lvl.unregisterChunkLoader(pin, cx, cz); } catch (Throwable ignored) {}
            }
        }
    }
}
