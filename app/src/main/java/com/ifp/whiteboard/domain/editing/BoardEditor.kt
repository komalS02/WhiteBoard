package com.ifp.whiteboard.domain.editing

import com.ifp.whiteboard.domain.models.BoardElement
import com.ifp.whiteboard.domain.models.BoardRect
import com.ifp.whiteboard.domain.models.EraseMark
import com.ifp.whiteboard.domain.models.Point
import com.ifp.whiteboard.domain.models.ShapeElement
import com.ifp.whiteboard.domain.models.ShapeType
import com.ifp.whiteboard.domain.models.StrokeElement
import com.ifp.whiteboard.domain.models.TextElement
import kotlin.math.hypot
import kotlin.math.max

// All board edits. Nothing is mutated, every function returns a new list.
class BoardEditor(private val measurer: ElementMeasurer) {

    fun add(elements: List<BoardElement>, element: BoardElement): List<BoardElement> =
        elements + element

    fun remove(elements: List<BoardElement>, id: Long): List<BoardElement> =
        elements.filterNot { it.id == id }

    fun replace(elements: List<BoardElement>, updated: BoardElement): List<BoardElement> =
        elements.map { if (it.id == updated.id) updated else it }

    fun move(elements: List<BoardElement>, id: Long, dx: Float, dy: Float): List<BoardElement> =
        elements.map { if (it.id == id) it.movedBy(dx, dy) else it }

    // returns the same list if nothing was hit, so we can skip the undo step
    fun erase(elements: List<BoardElement>, mark: EraseMark): List<BoardElement> {
        val area = mark.bounds() ?: return elements
        var changed = false
        val result = elements.map { element ->
            if (measurer.boundsOf(element).intersects(area)) {
                changed = true
                element.withErasure(mark)
            } else {
                element
            }
        }
        return if (changed) result else elements
    }

    // null if the drag was too small (probably just a tap)
    fun createShape(
        id: Long,
        type: ShapeType,
        dragStart: Point,
        dragEnd: Point,
        color: Int,
        width: Float,
        sides: Int,
    ): ShapeElement? {
        val end = ShapeGeometry.constrainEnd(type, dragStart, dragEnd)
        val rect = BoardRect.of(dragStart, end)
        if (max(rect.width, rect.height) < MIN_SHAPE_SIZE) return null
        val (first, second) = ShapeGeometry.normalize(type, dragStart, end)
        val safeSides = sides.coerceIn(ShapeElement.MIN_POLYGON_SIDES, ShapeElement.MAX_POLYGON_SIDES)
        return ShapeElement(id, type, first, second, color, width, safeSides)
    }

    // resize from bottom-right corner, top-left stays. erase marks scale too
    fun resizeShape(shape: ShapeElement, corner: Point): ShapeElement {
        val old = BoardRect.of(shape.start, shape.end)
        var newWidth = max(corner.x - old.left, MIN_SHAPE_SIZE)
        var newHeight = max(corner.y - old.top, MIN_SHAPE_SIZE)
        if (shape.type == ShapeType.CIRCLE) {
            newWidth = max(newWidth, newHeight)
            newHeight = newWidth
        }
        val scaleX = if (old.width > 0f) newWidth / old.width else 1f
        val scaleY = if (old.height > 0f) newHeight / old.height else 1f
        val transform = { p: Point ->
            Point(old.left + (p.x - old.left) * scaleX, old.top + (p.y - old.top) * scaleY)
        }
        return shape.copy(
            start = transform(shape.start),
            end = transform(shape.end),
            erasures = shape.erasures.map { mark -> mark.copy(points = mark.points.map(transform)) },
        )
    }

    // drag the bottom-right corner of the text box to [corner] to grow/shrink the font.
    // top-left stays put, text keeps its proportions, erase marks scale along with it
    fun resizeText(text: TextElement, corner: Point): TextElement {
        val old = measurer.boundsOf(text)
        if (old.width <= 0f || old.height <= 0f) return text
        val factor = max((corner.x - old.left) / old.width, (corner.y - old.top) / old.height)
        return withTextSize(text, text.size * factor)
    }

    // new font size, erase marks grow/shrink with it so they stay on the same letters
    fun withTextSize(text: TextElement, size: Float): TextElement {
        val newSize = size.coerceIn(MIN_TEXT_SIZE, MAX_TEXT_SIZE)
        if (newSize == text.size) return text
        val scale = newSize / text.size
        val origin = text.position
        val transform = { p: Point -> Point(origin.x + (p.x - origin.x) * scale, origin.y + (p.y - origin.y) * scale) }
        return text.copy(
            size = newSize,
            erasures = text.erasures.map { mark -> mark.copy(points = mark.points.map(transform), width = mark.width * scale) },
        )
    }

    // top-most element at this point. tolerance helps with thin lines
    fun hitTest(elements: List<BoardElement>, point: Point, tolerance: Float): BoardElement? =
        elements.lastOrNull { isHit(it, point, tolerance) }

    fun boundsOf(element: BoardElement): BoardRect = measurer.boundsOf(element)

    private fun isHit(element: BoardElement, point: Point, tolerance: Float): Boolean = when (element) {
        is StrokeElement -> isNearPolyline(element.points, point, element.width / 2f + tolerance)
        is ShapeElement -> if (element.type == ShapeType.LINE) {
            distanceToSegment(point, element.start, element.end) <= element.width / 2f + tolerance
        } else {
            BoardRect.of(element.start, element.end).inflate(element.width / 2f + tolerance).contains(point)
        }
        is TextElement -> measurer.boundsOf(element).inflate(tolerance).contains(point)
    }

    private fun isNearPolyline(points: List<Point>, point: Point, maxDistance: Float): Boolean {
        if (points.size == 1) return distance(point, points[0]) <= maxDistance
        for (index in 1 until points.size) {
            if (distanceToSegment(point, points[index - 1], points[index]) <= maxDistance) return true
        }
        return false
    }

    private fun distanceToSegment(p: Point, a: Point, b: Point): Float {
        val dx = b.x - a.x
        val dy = b.y - a.y
        val lengthSquared = dx * dx + dy * dy
        if (lengthSquared == 0f) return distance(p, a)
        val t = (((p.x - a.x) * dx + (p.y - a.y) * dy) / lengthSquared).coerceIn(0f, 1f)
        return distance(p, Point(a.x + t * dx, a.y + t * dy))
    }

    private fun distance(a: Point, b: Point): Float = hypot(a.x - b.x, a.y - b.y)

    companion object {
        // anything shorter than this is a tap, not a shape
        const val MIN_SHAPE_SIZE = 8f
        const val MIN_TEXT_SIZE = 8f
        const val MAX_TEXT_SIZE = 2000f
    }
}
