package com.ifp.whiteboard.presentation.viewmodels

import com.ifp.whiteboard.domain.models.BoardElement
import com.ifp.whiteboard.domain.models.SavedBoard
import com.ifp.whiteboard.domain.models.ShapeElement
import com.ifp.whiteboard.domain.models.ShapeType
import kotlin.math.abs

// current tool
enum class Tool(val shapeType: ShapeType? = null) {
    SELECT,
    PEN,
    ERASER,
    TEXT,
    RECTANGLE(ShapeType.RECTANGLE),
    CIRCLE(ShapeType.CIRCLE),
    LINE(ShapeType.LINE),
    POLYGON(ShapeType.POLYGON),
}

// in dp so it looks same on every screen
enum class Thickness(val penDp: Float, val eraserDp: Float) {
    THIN(3f, 24f),
    MEDIUM(6f, 48f),
    THICK(12f, 96f),
}

// text sizes in dp
enum class TextSize(val dp: Float) {
    SMALL(24f),
    MEDIUM(40f),
    LARGE(64f);

    companion object {
        fun closestTo(dp: Float): TextSize = entries.minBy { abs(it.dp - dp) }
    }
}

// everything the screen needs. immutable, VM swaps it on each change
data class WhiteboardUiState(
    val elements: List<BoardElement> = emptyList(),
    val tool: Tool = Tool.PEN,
    val color: Int,
    val thickness: Thickness = Thickness.MEDIUM,
    val strokeWidthPx: Float,
    val eraserWidthPx: Float,
    val textSize: TextSize = TextSize.MEDIUM,
    val polygonSides: Int = ShapeElement.DEFAULT_POLYGON_SIDES,
    val selectedId: Long? = null,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val isBusy: Boolean = false,
    val hasUnsavedChanges: Boolean = false,
) {
    val selectedElement: BoardElement?
        get() = selectedId?.let { id -> elements.firstOrNull { it.id == id } }
}

// for the "Open" dialog
data class SavedBoardsState(
    val isLoading: Boolean = false,
    val boards: List<SavedBoard> = emptyList(),
)

// messages for the user, activity maps them to strings
sealed class UiMessage {
    data class Saved(val fileName: String) : UiMessage()
    data class Exported(val fileName: String) : UiMessage()
    data object SaveFailed : UiMessage()
    data object ExportFailed : UiMessage()
    data object LoadFailed : UiMessage()
}
