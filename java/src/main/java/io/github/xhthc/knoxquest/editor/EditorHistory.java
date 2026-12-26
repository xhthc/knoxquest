package io.github.xhthc.knoxquest.editor;

import java.util.ArrayDeque;

/** One state per completed gesture or modal Apply. Never store a live game object. */
final class EditorHistory<T> {
    private final ArrayDeque<T> undo=new ArrayDeque<>(), redo=new ArrayDeque<>();
    void push(T previous) {
        if (undo.size()==100) undo.removeFirst();
        undo.addLast(previous); redo.clear();
    }
    T move(T current,boolean backwards) {
        var from=backwards?undo:redo;
        if (from.isEmpty()) return current;
        (backwards?redo:undo).addLast(current);
        return from.removeLast();
    }
}
