package com.ifp.whiteboard.presentation.views

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Matrix
import android.graphics.Paint
import android.os.Build
import android.os.Bundle
import android.os.Parcelable
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import com.ifp.whiteboard.R
import com.ifp.whiteboard.domain.editing.BoardEditor
import com.ifp.whiteboard.domain.models.BoardElement
import com.ifp.whiteboard.domain.models.BoardRect
import com.ifp.whiteboard.domain.models.EraseMark
import com.ifp.whiteboard.domain.models.Point
import com.ifp.whiteboard.domain.models.ShapeElement
import com.ifp.whiteboard.domain.models.ShapeType
import com.ifp.whiteboard.domain.models.StrokeElement
import com.ifp.whiteboard.domain.models.TextElement
import com.ifp.whiteboard.presentation.rendering.BoardRenderer
import com.ifp.whiteboard.presentation.rendering.PaintElementMeasurer
import com.ifp.whiteboard.presentation.viewmodels.Tool
import com.ifp.whiteboard.presentation.viewmodels.WhiteboardUiState
import kotlin.math.hypot

// The canvas view. Only draws the state and reports touches to the listener.
// 1 finger / stylus = current tool (stylus eraser end always erases)
// 2 fingers = pan + pinch zoom, cancels whatever the first finger was doing
// Board coords = screen px at 100% zoom, viewMatrix converts to screen.
class WhiteboardView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    // all coords are board coords
    interface Listener {
        fun onStrokeDrawn(points: List<Point>)
        fun onEraseDrawn(mark: EraseMark)
        fun onShapeDrawn(type: ShapeType, start: Point, end: Point)
        fun onTextTapped(position: Point, existing: TextElement?)
        fun onElementTapped(element: BoardElement?)
        fun onElementMoved(id: Long, dx: Float, dy: Float)
        fun onElementResized(id: Long, corner: Point)
        fun onElementLongPressed(element: BoardElement)
    }

    var listener: Listener? = null

    // gets the new scale whenever zoom changes, so the 100% button can show it
    var onZoomChanged: ((Float) -> Unit)? = null

    val zoom: Float get() = currentScale()

    private val measurer = PaintElementMeasurer()
    private val renderer = BoardRenderer(measurer)
    private val editor = BoardEditor(measurer)
    private var uiState: WhiteboardUiState? = null

    // Zoom and pan.
    private val viewMatrix = Matrix()
    private val inverseMatrix = Matrix()
    private val matrixValues = FloatArray(9)
    private val mapBuffer = FloatArray(2)

    // The touch in progress.
    private enum class Gesture { NONE, DRAW, ERASE, SHAPE, TEXT_TAP, MOVE, RESIZE, PAN_ZOOM }

    private var gesture = Gesture.NONE
    private var activePointerId = MotionEvent.INVALID_POINTER_ID
    private var downScreenX = 0f
    private var downScreenY = 0f
    private var downPoint = Point(0f, 0f)
    private var lastPoint = Point(0f, 0f)
    private var movedPastSlop = false
    private val livePoints = ArrayList<Point>()
    private var liveColor = 0
    private var liveWidth = 0f
    private var liveSides = ShapeElement.DEFAULT_POLYGON_SIDES
    private var liveShapeType: ShapeType? = null
    private var targetElement: BoardElement? = null
    private var resizePreview: BoardElement? = null
    private var lastFocusX = 0f
    private var lastFocusY = 0f
    private var lastSpan = 0f
    private var hasLastFocus = false

    // long press on an item with pen/shape/text tool -> jump to Select with that item picked
    private val longPressTimeout = ViewConfiguration.getLongPressTimeout().toLong()
    private val longPress = Runnable { onLongPress() }

    // Sizes and paints.
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    // finger taps on a big panel wobble a lot more than touchSlop allows
    private val tapSlop = maxOf(touchSlop, resources.getDimension(R.dimen.board_tap_slop))
    private val hitTolerance = resources.getDimension(R.dimen.board_hit_tolerance)
    private val handleRadius = resources.getDimension(R.dimen.board_handle_radius)
    private val selectionStroke = resources.getDimension(R.dimen.board_selection_stroke)
    private val selectionPadding = resources.getDimension(R.dimen.board_selection_padding)
    private val boardColor = context.getColor(R.color.board_background)
    private val selectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = context.getColor(R.color.accent)
    }
    private val handlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = context.getColor(R.color.accent)
    }
    private val eraserFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = context.getColor(R.color.eraser_highlight_fill)
    }
    private val eraserOutlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = context.getColor(R.color.eraser_highlight_outline)
    }

    // called on every state change
    fun render(state: WhiteboardUiState) {
        uiState = state
        // Stop a move/resize preview if its element disappeared (for example after undo).
        val target = targetElement
        if (target != null && state.elements.none { it.id == target.id }) resetGesture()
        invalidate()
    }

    // middle of what's on screen right now, in board coords
    fun visibleCenter(): Point = toBoard(width / 2f, height / 2f)

    // back to 100%, no pan
    fun resetZoom() {
        viewMatrix.reset()
        inverseMatrix.reset()
        invalidate()
        onZoomChanged?.invoke(1f)
    }


    // touch
    @SuppressLint("ClickableViewAccessibility") // performClick() is called for text-tool taps.
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val state = uiState ?: return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                startGesture(event, state)
            }
            // a palm or second finger landing mid-line shouldn't turn the line into a scroll
            MotionEvent.ACTION_POINTER_DOWN -> if (!isDrawing()) startPanZoom()
            MotionEvent.ACTION_MOVE -> if (gesture == Gesture.PAN_ZOOM) panZoom(event) else continueGesture(event)
            MotionEvent.ACTION_POINTER_UP -> onPointerUp(event, state)
            MotionEvent.ACTION_UP -> {
                if (gesture != Gesture.PAN_ZOOM) finishGesture(event, state)
                resetGesture()
            }
            MotionEvent.ACTION_CANCEL -> resetGesture()
        }
        invalidate()
        return true
    }

    override fun performClick(): Boolean = super.performClick()

    // already drawing / dragging something with the first finger
    private fun isDrawing(): Boolean = movedPastSlop && gesture in DRAWING_GESTURES

    private fun onPointerUp(event: MotionEvent, state: WhiteboardUiState) {
        if (gesture == Gesture.PAN_ZOOM) {
            hasLastFocus = false
            return
        }
        // the drawing finger lifted while another one is still resting: finish the line now,
        // then ignore the leftover finger until everything is up
        if (event.getPointerId(event.actionIndex) == activePointerId) {
            finishGesture(event, state)
            resetGesture()
        }
    }

    private fun startGesture(event: MotionEvent, state: WhiteboardUiState) {
        resetGesture()
        activePointerId = event.getPointerId(0)
        downScreenX = event.x
        downScreenY = event.y
        downPoint = toBoard(event.x, event.y)
        lastPoint = downPoint
        liveColor = state.color
        val shapeType = state.tool.shapeType
        val isStylusEraser = event.getToolType(0) == MotionEvent.TOOL_TYPE_ERASER
        when {
            isStylusEraser || state.tool == Tool.ERASER -> beginLine(Gesture.ERASE, state.eraserWidthPx)
            state.tool == Tool.PEN -> beginLine(Gesture.DRAW, state.strokeWidthPx)
            shapeType != null -> {
                gesture = Gesture.SHAPE
                liveShapeType = shapeType
                liveWidth = state.strokeWidthPx
                liveSides = state.polygonSides
            }
            state.tool == Tool.TEXT -> gesture = Gesture.TEXT_TAP
            state.tool == Tool.SELECT -> beginSelect(event, state)
        }
        // not for select (already selects on touch) or eraser (holding still there should just erase)
        if (gesture == Gesture.DRAW || gesture == Gesture.SHAPE || gesture == Gesture.TEXT_TAP) {
            postDelayed(longPress, longPressTimeout)
        }
    }

    private fun onLongPress() {
        val state = uiState ?: return
        if (movedPastSlop) return
        val hit = editor.hitTest(state.elements, downPoint, hitTolerance / currentScale()) ?: return
        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        val pointerId = activePointerId
        val down = downPoint
        resetGesture() // throws away the dot / shape preview the finger already started
        listener?.onElementLongPressed(hit)
        // keep the same finger going: dragging now moves the item, like with Select
        activePointerId = pointerId
        downPoint = down
        lastPoint = down
        gesture = Gesture.MOVE
        targetElement = hit
        invalidate()
    }

    private fun beginLine(kind: Gesture, width: Float) {
        gesture = kind
        liveWidth = width
        livePoints.add(downPoint)
    }

    private fun beginSelect(event: MotionEvent, state: WhiteboardUiState) {
        val selected = state.selectedElement
        if (selected != null && isOnResizeHandle(selected, event.x, event.y)) {
            gesture = Gesture.RESIZE
            targetElement = selected
            resizePreview = selected
            return
        }
        val hit = editor.hitTest(state.elements, downPoint, hitTolerance / currentScale())
        listener?.onElementTapped(hit)
        if (hit != null) {
            gesture = Gesture.MOVE
            targetElement = hit
        }
    }

    private fun continueGesture(event: MotionEvent) {
        val index = event.findPointerIndex(activePointerId)
        if (index < 0) return
        val slop = if (gesture == Gesture.TEXT_TAP) tapSlop else touchSlop
        if (hypot(event.getX(index) - downScreenX, event.getY(index) - downScreenY) > slop) {
            movedPastSlop = true
            removeCallbacks(longPress)
        }
        when (gesture) {
            Gesture.DRAW, Gesture.ERASE -> {
                for (h in 0 until event.historySize) {
                    addLivePoint(toBoard(event.getHistoricalX(index, h), event.getHistoricalY(index, h)))
                }
                addLivePoint(toBoard(event.getX(index), event.getY(index)))
            }
            Gesture.SHAPE, Gesture.MOVE -> lastPoint = toBoard(event.getX(index), event.getY(index))
            Gesture.RESIZE -> {
                lastPoint = toBoard(event.getX(index), event.getY(index))
                resizePreview = targetElement?.let(::resized)
            }
            else -> Unit
        }
    }

    private fun finishGesture(event: MotionEvent, state: WhiteboardUiState) {
        continueGesture(event)
        val listener = listener ?: return
        when (gesture) {
            Gesture.DRAW -> listener.onStrokeDrawn(livePoints.toList())
            Gesture.ERASE -> listener.onEraseDrawn(EraseMark(livePoints.toList(), liveWidth))
            Gesture.SHAPE -> liveShapeType?.let { listener.onShapeDrawn(it, downPoint, lastPoint) }
            Gesture.TEXT_TAP -> if (!movedPastSlop) {
                performClick()
                val texts = state.elements.filterIsInstance<TextElement>()
                val hit = editor.hitTest(texts, downPoint, hitTolerance / currentScale()) as? TextElement
                listener.onTextTapped(downPoint, hit)
            }
            Gesture.MOVE -> {
                val target = targetElement
                if (target != null && movedPastSlop) {
                    listener.onElementMoved(target.id, lastPoint.x - downPoint.x, lastPoint.y - downPoint.y)
                }
            }
            Gesture.RESIZE -> {
                val target = targetElement
                if (target != null && movedPastSlop) listener.onElementResized(target.id, resizeCorner(target))
            }
            Gesture.NONE, Gesture.PAN_ZOOM -> Unit
        }
    }

    private fun addLivePoint(point: Point) {
        val last = livePoints.lastOrNull()
        // Skip points closer than about one screen pixel: they add size, not detail.
        if (last != null && hypot(point.x - last.x, point.y - last.y) < 1f / currentScale()) return
        livePoints.add(point)
    }

    private fun resetGesture() {
        removeCallbacks(longPress)
        gesture = Gesture.NONE
        activePointerId = MotionEvent.INVALID_POINTER_ID
        movedPastSlop = false
        livePoints.clear()
        liveShapeType = null
        targetElement = null
        resizePreview = null
        hasLastFocus = false
    }

    // zoom and pan
    private fun startPanZoom() {
        if (gesture != Gesture.PAN_ZOOM) {
            resetGesture() // a second finger cancels the stroke or drag in progress
            gesture = Gesture.PAN_ZOOM
        }
        hasLastFocus = false
    }

    private fun panZoom(event: MotionEvent) {
        val count = event.pointerCount
        // pan/zoom needs two fingers. one finger left over after a pinch must not scroll the
        // board (that's what made lines scroll the screen); lift it and touch again to draw
        if (count < 2) {
            hasLastFocus = false
            return
        }
        var sumX = 0f
        var sumY = 0f
        for (i in 0 until count) {
            sumX += event.getX(i)
            sumY += event.getY(i)
        }
        val focusX = sumX / count
        val focusY = sumY / count
        var span = 0f
        for (i in 0 until count) span += hypot(event.getX(i) - focusX, event.getY(i) - focusY)
        span /= count

        if (hasLastFocus) {
            if (count >= 2 && lastSpan > 0f && span > 0f) {
                val scale = currentScale()
                val target = (scale * span / lastSpan).coerceIn(MIN_ZOOM, MAX_ZOOM)
                viewMatrix.postScale(target / scale, target / scale, focusX, focusY)
                if (target != scale) onZoomChanged?.invoke(target)
            }
            viewMatrix.postTranslate(focusX - lastFocusX, focusY - lastFocusY)
            viewMatrix.invert(inverseMatrix)
        }
        lastFocusX = focusX
        lastFocusY = focusY
        lastSpan = span
        hasLastFocus = true
    }

    private fun currentScale(): Float {
        viewMatrix.getValues(matrixValues)
        return matrixValues[Matrix.MSCALE_X]
    }

    private fun toBoard(x: Float, y: Float): Point {
        mapBuffer[0] = x
        mapBuffer[1] = y
        inverseMatrix.mapPoints(mapBuffer)
        return Point(mapBuffer[0], mapBuffer[1])
    }

    private fun resized(element: BoardElement): BoardElement = when (element) {
        is ShapeElement -> editor.resizeShape(element, resizeCorner(element))
        is TextElement -> editor.resizeText(element, resizeCorner(element))
        else -> element
    }

    // shapes follow the finger. for text the handle sits on the dashed box a bit outside the
    // text, so use how far the finger moved, otherwise the text jumps on the first move
    private fun resizeCorner(element: BoardElement): Point {
        if (element !is TextElement) return lastPoint
        val bounds = editor.boundsOf(element)
        return Point(bounds.right + lastPoint.x - downPoint.x, bounds.bottom + lastPoint.y - downPoint.y)
    }

    // bottom-right handle in board coords, null for things that can't be resized (strokes)
    private fun handlePoint(element: BoardElement, scale: Float): Point? = when (element) {
        is ShapeElement -> BoardRect.of(element.start, element.end).let { Point(it.right, it.bottom) }
        is TextElement -> editor.boundsOf(element).inflate(selectionPadding / scale).let { Point(it.right, it.bottom) }
        else -> null
    }

    private fun isOnResizeHandle(element: BoardElement, screenX: Float, screenY: Float): Boolean {
        val handle = handlePoint(element, currentScale()) ?: return false
        mapBuffer[0] = handle.x
        mapBuffer[1] = handle.y
        viewMatrix.mapPoints(mapBuffer)
        return hypot(screenX - mapBuffer[0], screenY - mapBuffer[1]) <= handleRadius * HANDLE_TOUCH_FACTOR
    }

    // drawing
    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(boardColor)
        val state = uiState ?: return
        val scale = currentScale()
        canvas.save()
        canvas.concat(viewMatrix)

        val preview: BoardElement? = when (gesture) {
            Gesture.MOVE -> targetElement?.takeIf { movedPastSlop }
                ?.movedBy(lastPoint.x - downPoint.x, lastPoint.y - downPoint.y)
            Gesture.RESIZE -> resizePreview
            else -> null
        }
        val liveErase = if (gesture == Gesture.ERASE && livePoints.isNotEmpty()) {
            EraseMark(livePoints, liveWidth)
        } else {
            null
        }
        renderer.draw(canvas, state.elements, preview, liveErase)

        when (gesture) {
            Gesture.DRAW -> if (livePoints.isNotEmpty()) {
                renderer.drawPreview(canvas, StrokeElement(PREVIEW_ID, livePoints, liveColor, liveWidth))
            }
            Gesture.SHAPE -> liveShapeType?.let { type ->
                editor.createShape(PREVIEW_ID, type, downPoint, lastPoint, liveColor, liveWidth, liveSides)
                    ?.let { renderer.drawPreview(canvas, it) }
            }
            Gesture.ERASE -> drawEraserCursor(canvas, scale)
            else -> Unit
        }

        val selected = when {
            preview != null -> preview
            gesture == Gesture.MOVE -> targetElement
            else -> state.selectedElement
        }
        if (selected != null) drawSelection(canvas, selected, state.tool, scale)
        canvas.restore()
    }

    private fun drawSelection(canvas: Canvas, element: BoardElement, tool: Tool, scale: Float) {
        val bounds = editor.boundsOf(element).inflate(selectionPadding / scale)
        selectionPaint.strokeWidth = selectionStroke / scale
        val dash = DASH_LENGTH * selectionStroke / scale
        selectionPaint.pathEffect = DashPathEffect(floatArrayOf(dash, dash), 0f)
        canvas.drawRect(bounds.left, bounds.top, bounds.right, bounds.bottom, selectionPaint)
        if (tool == Tool.SELECT) {
            handlePoint(element, scale)?.let { canvas.drawCircle(it.x, it.y, handleRadius / scale, handlePaint) }
        }
    }

    private fun drawEraserCursor(canvas: Canvas, scale: Float) {
        val last = livePoints.lastOrNull() ?: return
        val radius = liveWidth / 2f
        eraserOutlinePaint.strokeWidth = selectionStroke / scale
        canvas.drawCircle(last.x, last.y, radius, eraserFillPaint)
        canvas.drawCircle(last.x, last.y, radius, eraserOutlinePaint)
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(longPress)
        super.onDetachedFromWindow()
    }

    // save/restore zoom on rotation
    override fun onSaveInstanceState(): Parcelable {
        viewMatrix.getValues(matrixValues)
        return Bundle().apply {
            putParcelable(KEY_SUPER_STATE, super.onSaveInstanceState())
            putFloatArray(KEY_MATRIX, matrixValues.copyOf())
        }
    }

    override fun onRestoreInstanceState(state: Parcelable?) {
        if (state !is Bundle) {
            super.onRestoreInstanceState(state)
            return
        }
        state.getFloatArray(KEY_MATRIX)?.takeIf { it.size == 9 }?.let {
            viewMatrix.setValues(it)
            viewMatrix.invert(inverseMatrix)
            onZoomChanged?.invoke(currentScale())
        }
        val superState = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            state.getParcelable(KEY_SUPER_STATE, Parcelable::class.java)
        } else {
            @Suppress("DEPRECATION")
            state.getParcelable(KEY_SUPER_STATE)
        }
        super.onRestoreInstanceState(superState)
    }

    companion object {
        private val DRAWING_GESTURES = setOf(Gesture.DRAW, Gesture.ERASE, Gesture.SHAPE, Gesture.MOVE, Gesture.RESIZE)
        const val MIN_ZOOM = 0.25f
        const val MAX_ZOOM = 5f
        private const val PREVIEW_ID = -1L
        private const val HANDLE_TOUCH_FACTOR = 2.5f
        private const val DASH_LENGTH = 4f
        private const val KEY_SUPER_STATE = "superState"
        private const val KEY_MATRIX = "matrix"
    }
}
