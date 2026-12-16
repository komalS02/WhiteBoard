package com.ifp.whiteboard.domain.editing

// undo/redo with snapshots. cheap since unchanged elements are shared
// only keeps the last `limit` steps
class UndoRedoHistory<T>(private val limit: Int = 100) {

    private val undoStack = ArrayDeque<T>()
    private val redoStack = ArrayDeque<T>()

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    // call this before changing current. clears redo
    fun record(current: T) {
        undoStack.addLast(current)
        if (undoStack.size > limit) undoStack.removeFirst()
        redoStack.clear()
    }

    // null if nothing to undo
    fun undo(current: T): T? {
        val previous = undoStack.removeLastOrNull() ?: return null
        redoStack.addLast(current)
        return previous
    }

    // null if nothing to redo
    fun redo(current: T): T? {
        val next = redoStack.removeLastOrNull() ?: return null
        undoStack.addLast(current)
        return next
    }
}
