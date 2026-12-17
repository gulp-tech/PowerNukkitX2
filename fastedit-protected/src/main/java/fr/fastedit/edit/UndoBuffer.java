package fr.fastedit.edit;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

/**
 * History buffer keyed by <em>transaction</em>. A paste is streamed as many
 * internal segments but shares one transaction id, so a single {@code //undo}
 * reverts the whole structure at once. A global block budget caps retained
 * blocks: once exceeded the oldest transactions are evicted so the heap can
 * never blow up regardless of edit size.
 */
public final class UndoBuffer {

    public record Entry(String levelName, List<BlockChange> changes, long txn) {}

    /** ~96 B per retained change → ~16M blocks ≈ ~1.5 GB worst case ceiling. */
    public static final long MAX_TOTAL_BLOCKS = 16_000_000L;

    private static final AtomicLong TXN = new AtomicLong(1);
    public static long nextTxn() { return TXN.getAndIncrement(); }

    private final Deque<Entry> undo = new ArrayDeque<>();
    private final Deque<Entry> redo = new ArrayDeque<>();
    private long undoBlocks;
    private long redoBlocks;

    public UndoBuffer() {}
    public UndoBuffer(int ignoredCapacity) {}

    public void push(Entry e) {
        undo.push(e);
        undoBlocks += e.changes().size();
        redo.clear();
        redoBlocks = 0;
        while (undoBlocks > MAX_TOTAL_BLOCKS && undo.size() > 1) {
            Entry old = undo.pollLast();
            undoBlocks -= old.changes().size();
        }
    }

    /** Pops every entry of the newest transaction (the whole last edit). */
    public List<Entry> popUndoGroup() {
        if (undo.isEmpty()) return List.of();
        long txn = undo.peek().txn();
        List<Entry> group = new ArrayList<>();
        while (!undo.isEmpty() && undo.peek().txn() == txn) {
            Entry e = undo.poll();
            undoBlocks -= e.changes().size();
            group.add(e);
            redo.push(e);
            redoBlocks += e.changes().size();
        }
        while (redoBlocks > MAX_TOTAL_BLOCKS && redo.size() > 1) {
            Entry old = redo.pollLast();
            redoBlocks -= old.changes().size();
        }
        return group;
    }

    public List<Entry> popRedoGroup() {
        if (redo.isEmpty()) return List.of();
        long txn = redo.peek().txn();
        List<Entry> group = new ArrayList<>();
        while (!redo.isEmpty() && redo.peek().txn() == txn) {
            Entry e = redo.poll();
            redoBlocks -= e.changes().size();
            group.add(e);
            undo.push(e);
            undoBlocks += e.changes().size();
        }
        while (undoBlocks > MAX_TOTAL_BLOCKS && undo.size() > 1) {
            Entry old = undo.pollLast();
            undoBlocks -= old.changes().size();
        }
        return group;
    }

    /**
     * Move a group that {@link #popUndoGroup()} already transferred to the
     * redo stack back onto the undo stack, restoring the exact pre-pop layout
     * (head order = the group's original order). Entries are compared by
     * reference so equal-valued edits cannot be confused. Returns false
     * (leaving the stacks untouched) if the group is no longer where the pop
     * left it — e.g. a new edit cleared redo in the meantime.
     */
    public boolean cancelUndoPop(List<Entry> group) {
        return cancelPop(redo, undo, group, true);
    }

    /** Inverse of {@link #popRedoGroup()}: returns the group from undo back to redo. */
    public boolean cancelRedoPop(List<Entry> group) {
        return cancelPop(undo, redo, group, false);
    }

    /**
     * Shared cancel: {@code src} holds the group at its head in reverse group
     * order (push order of the matching pop); {@code dst} receives it back so
     * the head of {@code dst} becomes the group's first element again.
     */
    private boolean cancelPop(Deque<Entry> src, Deque<Entry> dst, List<Entry> group, boolean undoSide) {
        if (group.isEmpty()) return true;
        List<Entry> removed = new ArrayList<>(group.size());
        for (int i = group.size() - 1; i >= 0; i--) {
            Entry top = src.poll();
            if (top != group.get(i)) {
                // Not our layout (history moved on): put back what we took.
                for (int j = removed.size() - 1; j >= 0; j--) src.push(removed.get(j));
                return false;
            }
            removed.add(top);
            if (undoSide) redoBlocks -= top.changes().size();
            else undoBlocks -= top.changes().size();
        }
        for (int i = group.size() - 1; i >= 0; i--) {
            Entry e = group.get(i);
            dst.push(e);
            if (undoSide) undoBlocks += e.changes().size();
            else redoBlocks += e.changes().size();
        }
        return true;
    }

    public int undoSize() { return undo.size(); }
    public int redoSize() { return redo.size(); }

    /** Drops the whole undo/redo history (//clearhistory). */
    public void clear() {
        undo.clear();
        redo.clear();
        undoBlocks = 0;
        redoBlocks = 0;
    }
}
