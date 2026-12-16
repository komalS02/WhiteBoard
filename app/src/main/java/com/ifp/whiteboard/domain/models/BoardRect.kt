package com.ifp.whiteboard.domain.models

import kotlin.math.max
import kotlin.math.min

// always normalized, left <= right and top <= bottom
data class BoardRect(val left: Float, val top: Float, val right: Float, val bottom: Float) {

    val width: Float get() = right - left
    val height: Float get() = bottom - top

    fun contains(point: Point): Boolean =
        point.x in left..right && point.y in top..bottom

    fun intersects(other: BoardRect): Boolean =
        left <= other.right && other.left <= right && top <= other.bottom && other.top <= bottom

    fun inflate(amount: Float): BoardRect =
        BoardRect(left - amount, top - amount, right + amount, bottom + amount)

    fun union(other: BoardRect): BoardRect = BoardRect(
        min(left, other.left), min(top, other.top), max(right, other.right), max(bottom, other.bottom)
    )

    companion object {

        // corners can be in any order
        fun of(a: Point, b: Point): BoardRect =
            BoardRect(min(a.x, b.x), min(a.y, b.y), max(a.x, b.x), max(a.y, b.y))

        // bounding box of the points, null if empty
        fun around(points: List<Point>): BoardRect? {
            if (points.isEmpty()) return null
            var left = points[0].x
            var top = points[0].y
            var right = left
            var bottom = top
            for (point in points) {
                left = min(left, point.x)
                top = min(top, point.y)
                right = max(right, point.x)
                bottom = max(bottom, point.y)
            }
            return BoardRect(left, top, right, bottom)
        }
    }
}
