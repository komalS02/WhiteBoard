package com.ifp.whiteboard.domain.editing

import com.ifp.whiteboard.domain.models.BoardRect
import com.ifp.whiteboard.domain.models.Point
import com.ifp.whiteboard.domain.models.ShapeType
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

// shared by the live preview and the final shape so they match
object ShapeGeometry {

    // circle has to stay round, so force a square box in the drag direction
    fun constrainEnd(type: ShapeType, start: Point, end: Point): Point {
        if (type != ShapeType.CIRCLE) return end
        val dx = end.x - start.x
        val dy = end.y - start.y
        val side = max(abs(dx), abs(dy))
        return Point(start.x + side * directionOf(dx), start.y + side * directionOf(dy))
    }

    // lines keep direction, everything else becomes top-left / bottom-right
    fun normalize(type: ShapeType, start: Point, end: Point): Pair<Point, Point> {
        if (type == ShapeType.LINE) return start to end
        val rect = BoardRect.of(start, end)
        return Point(rect.left, rect.top) to Point(rect.right, rect.bottom)
    }

    // regular polygon inside bounds, first point at the top
    fun polygonVertices(bounds: BoardRect, sides: Int): List<Point> {
        val centerX = (bounds.left + bounds.right) / 2f
        val centerY = (bounds.top + bounds.bottom) / 2f
        val radiusX = bounds.width / 2f
        val radiusY = bounds.height / 2f
        return List(sides) { index ->
            val angle = -PI / 2 + 2 * PI * index / sides
            Point(
                (centerX + radiusX * cos(angle)).toFloat(),
                (centerY + radiusY * sin(angle)).toFloat(),
            )
        }
    }

    private fun directionOf(delta: Float): Float = if (delta < 0f) -1f else 1f
}
