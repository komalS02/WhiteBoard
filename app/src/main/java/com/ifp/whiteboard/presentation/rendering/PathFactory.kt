package com.ifp.whiteboard.presentation.rendering

import android.graphics.Path
import com.ifp.whiteboard.domain.models.Point

// board points -> android Path
object PathFactory {

    // smooths the stroke with quad curves between midpoints.
    // null for < 2 points (single point is drawn as a dot)
    fun smooth(points: List<Point>): Path? {
        if (points.size < 2) return null
        val path = Path()
        path.moveTo(points[0].x, points[0].y)
        for (index in 1 until points.size) {
            val previous = points[index - 1]
            val current = points[index]
            path.quadTo(previous.x, previous.y, (previous.x + current.x) / 2f, (previous.y + current.y) / 2f)
        }
        val last = points.last()
        path.lineTo(last.x, last.y)
        return path
    }

    fun closedPolygon(vertices: List<Point>): Path {
        val path = Path()
        vertices.forEachIndexed { index, point ->
            if (index == 0) path.moveTo(point.x, point.y) else path.lineTo(point.x, point.y)
        }
        path.close()
        return path
    }
}
