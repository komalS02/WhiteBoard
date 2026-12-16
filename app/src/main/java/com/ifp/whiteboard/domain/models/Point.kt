package com.ifp.whiteboard.domain.models

// x/y in board px
data class Point(val x: Float, val y: Float) {

    fun offset(dx: Float, dy: Float): Point = Point(x + dx, y + dy)
}
