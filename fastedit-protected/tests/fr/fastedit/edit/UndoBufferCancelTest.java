package fr.fastedit.edit;

import fr.fastedit.math.Vec3;
import org.powernukkitx.block.BlockState;
import java.util.List;

/**
 * Atomic history: a popped group can be cancelled back onto its original
 * stack with the exact pre-pop layout, or refused when the history moved on.
 * Pure data-structure test — no server, no engine.
 */
public class UndoBufferCancelTest {
    private static void check(boolean ok, String why) { if (!ok) throw new AssertionError(why); }

    private static BlockState state() { return null; }  // BlockChange tolerates null for history math

    private static UndoBuffer.Entry entry(long txn, String tag) {
        // Distinct change lists give every entry a unique identity.
        return new UndoBuffer.Entry("world",
            List.of(new BlockChange(new Vec3(tag.hashCode(), 0, 0), state())), txn);
    }

    public static void main(String[] args) {
        // 1. pop → cancel restores stack size and the exact pop result.
        var buf = new UndoBuffer();
        var a = entry(1, "a");
        var b = entry(1, "b");
        var c = entry(2, "c");
        buf.push(a); buf.push(b); buf.push(c);
        check(buf.undoSize() == 3 && buf.redoSize() == 0, "initial stacks");
        var popped = buf.popUndoGroup();
        check(popped.size() == 1 && popped.get(0) == c, "newest txn popped first");
        check(buf.undoSize() == 2 && buf.redoSize() == 1, "pop moved the group");
        check(buf.cancelUndoPop(popped), "cancel accepts the popped group");
        check(buf.undoSize() == 3 && buf.redoSize() == 0, "cancel restored sizes");
        var again = buf.popUndoGroup();
        check(again.size() == 1 && again.get(0) == c, "same entry pops again after cancel");
        buf.cancelUndoPop(again);

        // 2. multi-entry transaction keeps its order through pop+cancel.
        var d = entry(3, "d");
        var e = entry(3, "e");
        buf.push(d);
        buf.push(e);
        var multi = buf.popUndoGroup();
        check(multi.size() == 2 && multi.get(0) == e && multi.get(1) == d,
            "group pops newest entry first");
        check(buf.cancelUndoPop(multi), "multi-entry cancel");
        check(buf.undoSize() == 5 && buf.redoSize() == 0, "multi-entry sizes restored");
        var multiAgain = buf.popUndoGroup();
        check(multiAgain.size() == 2 && multiAgain.get(0) == e && multiAgain.get(1) == d,
            "order preserved after cancel");
        buf.cancelUndoPop(multiAgain);

        // 3. a foreign list is refused without touching the stacks.
        var foreign = List.of(entry(9, "x"));
        check(!buf.cancelUndoPop(foreign), "foreign group refused");
        check(buf.undoSize() == 5 && buf.redoSize() == 0, "refusal left stacks untouched");

        // 4. a new edit clears redo → the earlier pop can no longer be cancelled.
        var popped2 = buf.popUndoGroup();
        check(popped2.size() == 2, "second pop");
        buf.push(entry(4, "new"));  // push clears redo
        check(!buf.cancelUndoPop(popped2), "cancel refused after redo was cleared");
        check(buf.undoSize() == 4 && buf.redoSize() == 0,
            "only the new edit remains undoable, nothing duplicated");

        // 5. redo side: popRedoGroup → cancelRedoPop restores the redo stack.
        var buf2 = new UndoBuffer();
        var p = entry(1, "p");
        var q = entry(1, "q");
        buf2.push(p); buf2.push(q);
        var undone = buf2.popUndoGroup();
        check(undone.size() == 2 && buf2.undoSize() == 0 && buf2.redoSize() == 2,
            "undo moved the group to redo");
        var redone = buf2.popRedoGroup();
        check(redone.size() == 2 && redone.get(0) == p && redone.get(1) == q,
            "redo pops in original edit order");
        check(buf2.undoSize() == 2 && buf2.redoSize() == 0, "redo pop moved the group");
        check(buf2.cancelRedoPop(redone), "redo cancel accepted");
        check(buf2.undoSize() == 0 && buf2.redoSize() == 2, "redo cancel restored sizes");
        var redoneAgain = buf2.popRedoGroup();
        check(redoneAgain.size() == 2 && redoneAgain.get(0) == p && redoneAgain.get(1) == q,
            "same group pops again after redo cancel");

        System.out.println("UndoBuffer cancel tests passed");
    }
}
