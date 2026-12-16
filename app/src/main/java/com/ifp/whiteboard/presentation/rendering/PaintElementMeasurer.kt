package com.ifp.whiteboard.presentation.rendering

import android.graphics.Paint
import com.ifp.whiteboard.domain.editing.ElementMeasurer
import com.ifp.whiteboard.domain.models.BoardElement
import com.ifp.whiteboard.domain.models.BoardRect
import com.ifp.whiteboard.domain.models.ShapeElement
import com.ifp.whiteboard.domain.models.StrokeElement
import com.ifp.whiteboard.domain.models.TextElement

// uses real text metrics. main thread only
class PaintElementMeasurer : ElementMeasurer {

    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun boundsOf(element: BoardElement): BoardRect = when (element) {
        is StrokeElement -> (BoardRect.around(element.points) ?: EMPTY).inflate(element.width / 2f)
        is ShapeElement -> BoardRect.of(element.start, element.end).inflate(element.width / 2f)
        is TextElement -> textBounds(element)
    }

    private fun textBounds(element: TextElement): BoardRect {
        TextStyle.apply(textPaint, element.size)
        val lines = TextStyle.lines(element.text)
        val width = lines.maxOf { textPaint.measureText(it) }
        val height = lines.size * textPaint.fontSpacing
        val x = element.position.x
        val y = element.position.y
        return BoardRect(x, y, x + width, y + height)
    }

    private companion object {
        val EMPTY = BoardRect(0f, 0f, 0f, 0f)
    }
}
