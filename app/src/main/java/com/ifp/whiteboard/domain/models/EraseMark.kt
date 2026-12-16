package com.ifp.whiteboard.domain.models

// one eraser drag. gets added to every element it touches
data class EraseMark(val points: List<Point>, val width: Float) {

    // null when there are no points
    fun bounds(): BoardRect? = BoardRect.around(points)?.inflate(width / 2f)

    fun movedBy(dx: Float, dy: Float): EraseMark =
        copy(points = points.map { it.offset(dx, dy) })
}
