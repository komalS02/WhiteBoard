package com.ifp.whiteboard.presentation.viewmodels

import android.graphics.Bitmap
import com.ifp.whiteboard.domain.editing.BoardEditor
import com.ifp.whiteboard.domain.editing.UndoRedoHistory
import com.ifp.whiteboard.domain.models.Board
import com.ifp.whiteboard.domain.models.BoardElement
import com.ifp.whiteboard.domain.models.EraseMark
import com.ifp.whiteboard.domain.models.Point
import com.ifp.whiteboard.domain.models.SavedBoard
import com.ifp.whiteboard.domain.models.ShapeElement
import com.ifp.whiteboard.domain.models.ShapeType
import com.ifp.whiteboard.domain.models.StrokeElement
import com.ifp.whiteboard.domain.models.TextElement
import com.ifp.whiteboard.domain.usecases.ExportImageUseCase
import com.ifp.whiteboard.domain.usecases.GetSavedBoardsUseCase
import com.ifp.whiteboard.domain.usecases.SaveBoardUseCase
import com.ifp.whiteboard.presentation.common.ObservableValue
import com.ifp.whiteboard.presentation.common.OneTimeEvent
import com.ifp.whiteboard.presentation.common.TaskRunner
import java.io.ByteArrayOutputStream

// Board state + logic. Survives rotation (MainActivity keeps it via
// onRetainNonConfigurationInstance) so don't keep any View/Activity refs in here.
// Call everything from the main thread.
class WhiteboardViewModel(
    private val editor: BoardEditor,
    private val saveBoard: SaveBoardUseCase,
    private val getSavedBoards: GetSavedBoardsUseCase,
    private val exportImage: ExportImageUseCase,
    private val taskRunner: TaskRunner,
    private val density: Float,
    defaultColor: Int,
) {
    val state = ObservableValue(
        WhiteboardUiState(
            color = defaultColor,
            strokeWidthPx = Thickness.MEDIUM.penDp * density,
            eraserWidthPx = Thickness.MEDIUM.eraserDp * density,
        )
    )
    val savedBoards = ObservableValue(SavedBoardsState())
    val messages = ObservableValue<OneTimeEvent<UiMessage>?>(null)

    private val history = UndoRedoHistory<List<BoardElement>>()
    private var nextId = 1L

    private val current: WhiteboardUiState get() = state.value

    // tool settings
    fun selectTool(tool: Tool) {
        update { it.copy(tool = tool, selectedId = null) }
    }

    // also recolors the selected element
    fun selectColor(color: Int) {
        val selected = current.selectedElement
        update { it.copy(color = color) }
        if (selected != null && selected.color != color) {
            commit(editor.replace(current.elements, selected.withColor(color)))
        }
    }

    // also changes width of selected stroke/shape
    fun selectThickness(thickness: Thickness) {
        update {
            it.copy(
                thickness = thickness,
                strokeWidthPx = thickness.penDp * density,
                eraserWidthPx = thickness.eraserDp * density,
            )
        }
        val width = thickness.penDp * density
        val resized = when (val selected = current.selectedElement) {
            is StrokeElement -> selected.copy(width = width).takeIf { it != selected }
            is ShapeElement -> selected.copy(width = width).takeIf { it != selected }
            else -> null
        }
        if (resized != null) commit(editor.replace(current.elements, resized))
    }

    // 4 -> 5 -> ... -> 8 -> back to 4
    fun cyclePolygonSides() {
        update {
            val next = if (it.polygonSides >= MAX_PICKER_SIDES) ShapeElement.MIN_POLYGON_SIDES else it.polygonSides + 1
            it.copy(polygonSides = next)
        }
    }

    // drawing
    fun addStroke(points: List<Point>) {
        if (points.isEmpty()) return
        val stroke = StrokeElement(newId(), points, current.color, current.strokeWidthPx)
        commit(editor.add(current.elements, stroke))
    }

    fun erase(mark: EraseMark) {
        val updated = editor.erase(current.elements, mark)
        if (updated !== current.elements) commit(updated)
    }

    fun addShape(type: ShapeType, dragStart: Point, dragEnd: Point) {
        val shape = editor.createShape(
            newId(), type, dragStart, dragEnd, current.color, current.strokeWidthPx, current.polygonSides
        ) ?: return
        commit(editor.add(current.elements, shape))
    }

    // centered = position is where the middle of the text should go (used by the toolbar button)
    fun addText(position: Point, text: String, size: TextSize, centered: Boolean = false) {
        update { it.copy(textSize = size) }
        val clean = text.trimEnd()
        if (clean.isBlank()) return
        var element = TextElement(newId(), clean, position, current.color, size.dp * density)
        if (centered) {
            val bounds = editor.boundsOf(element)
            element = element.movedBy(-(bounds.right - bounds.left) / 2f, -(bounds.bottom - bounds.top) / 2f)
        }
        // don't leave it selected, otherwise the next color/size pick edits this text
        // instead of the next one (and wipes the redo history)
        commit(editor.add(current.elements, element))
    }

    // empty text = delete the box
    fun updateText(id: Long, text: String, size: TextSize) {
        val old = findElement(id) as? TextElement ?: return
        update { it.copy(textSize = size) }
        val clean = text.trimEnd()
        if (clean.isBlank()) {
            deleteElement(id)
            return
        }
        // Keep the exact size unless the user picked a different preset.
        val newSize = if (size == textSizeOf(old)) old.size else size.dp * density
        val updated = if (clean != old.text) {
            // different words now, old erase marks would land on the wrong letters
            old.copy(text = clean, size = newSize, erasures = emptyList())
        } else {
            editor.withTextSize(old, newSize)
        }
        if (updated != old) commit(editor.replace(current.elements, updated))
    }

    // closest preset for an existing text box
    fun textSizeOf(element: TextElement): TextSize = TextSize.closestTo(element.size / density)

    // selection
    fun selectElement(id: Long?) {
        if (current.selectedId != id) update { it.copy(selectedId = id) }
    }

    fun moveElement(id: Long, dx: Float, dy: Float) {
        if ((dx == 0f && dy == 0f) || findElement(id) == null) return
        commit(editor.move(current.elements, id, dx, dy))
    }

    // shapes resize their box, text changes its font size
    fun resizeElement(id: Long, corner: Point) {
        val old = findElement(id) ?: return
        val resized = when (old) {
            is ShapeElement -> editor.resizeShape(old, corner)
            is TextElement -> editor.resizeText(old, corner)
            else -> return
        }
        if (resized != old) commit(editor.replace(current.elements, resized))
    }

    fun deleteElement(id: Long) {
        if (findElement(id) != null) commit(editor.remove(current.elements, id))
    }

    fun deleteSelected() {
        current.selectedId?.let(::deleteElement)
    }

    fun clearBoard() {
        if (current.elements.isNotEmpty()) commit(emptyList())
    }

    // undo / redo
    fun undo() {
        history.undo(current.elements)?.let { showElements(it) }
    }

    fun redo() {
        history.redo(current.elements)?.let { showElements(it) }
    }

    // files
    fun save() {
        if (current.isBusy || current.elements.isEmpty()) return
        val saving = current.elements
        update { it.copy(isBusy = true) }
        taskRunner.run(
            task = { saveBoard(Board(saving)) },
            onSuccess = { fileName ->
                // Anything drawn while saving is still unsaved.
                update { it.copy(isBusy = false, hasUnsavedChanges = it.elements !== saving) }
                showMessage(UiMessage.Saved(fileName))
            },
            onError = {
                update { it.copy(isBusy = false) }
                showMessage(UiMessage.SaveFailed)
            },
        )
    }

    fun refreshSavedBoards() {
        savedBoards.value = savedBoards.value.copy(isLoading = true)
        taskRunner.run(
            task = { getSavedBoards() },
            onSuccess = { boards -> savedBoards.value = SavedBoardsState(isLoading = false, boards = boards) },
            onError = {
                savedBoards.value = SavedBoardsState(isLoading = false)
                showMessage(UiMessage.LoadFailed)
            },
        )
    }

    // can be undone
    fun openBoard(saved: SavedBoard) {
        // Fresh ids, so they never clash with elements kept in the undo history.
        val elements = saved.board.elements.map { it.withId(newId()) }
        history.record(current.elements)
        showElements(elements)
        update { it.copy(selectedId = null, hasUnsavedChanges = false) }
    }

    // bitmap gets recycled here, don't use it after
    fun exportPng(bitmap: Bitmap) {
        if (current.isBusy) {
            bitmap.recycle()
            return
        }
        update { it.copy(isBusy = true) }
        taskRunner.run(
            task = {
                val bytes = ByteArrayOutputStream().use { stream ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, PNG_QUALITY, stream)
                    stream.toByteArray()
                }
                bitmap.recycle()
                exportImage(bytes)
            },
            onSuccess = { fileName ->
                update { it.copy(isBusy = false) }
                showMessage(UiMessage.Exported(fileName))
            },
            onError = {
                update { it.copy(isBusy = false) }
                showMessage(UiMessage.ExportFailed)
            },
        )
    }

    fun reportExportFailed() {
        showMessage(UiMessage.ExportFailed)
    }

    // screen is gone for good
    fun onCleared() {
        state.removeAllObservers()
        savedBoards.removeAllObservers()
        messages.removeAllObservers()
    }

    // helpers
    // push undo step and update
    private fun commit(newElements: List<BoardElement>) {
        history.record(current.elements)
        showElements(newElements)
    }

    private fun showElements(elements: List<BoardElement>) {
        val selectedId = current.selectedId?.takeIf { id -> elements.any { it.id == id } }
        update {
            it.copy(
                elements = elements,
                selectedId = selectedId,
                canUndo = history.canUndo,
                canRedo = history.canRedo,
                hasUnsavedChanges = true,
            )
        }
    }

    private fun findElement(id: Long): BoardElement? = current.elements.firstOrNull { it.id == id }

    private fun newId(): Long = nextId++

    private fun showMessage(message: UiMessage) {
        messages.value = OneTimeEvent(message)
    }

    private inline fun update(change: (WhiteboardUiState) -> WhiteboardUiState) {
        state.value = change(state.value)
    }

    private companion object {
        const val MAX_PICKER_SIDES = 8
        const val PNG_QUALITY = 100
    }
}
