package com.ifp.whiteboard.presentation.rendering

import android.graphics.Paint
import android.graphics.Typeface

// keep text paint in one place so drawing and measuring match
object TextStyle {

    fun apply(paint: Paint, size: Float) {
        paint.typeface = Typeface.SANS_SERIF
        paint.textSize = size
        paint.style = Paint.Style.FILL
    }

    fun lines(text: String): List<String> = text.split('\n')
}
