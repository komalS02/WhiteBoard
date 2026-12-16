package com.ifp.whiteboard.presentation.rendering

import android.graphics.Bitmap
import android.graphics.Canvas
import com.ifp.whiteboard.domain.editing.ElementMeasurer
import com.ifp.whiteboard.domain.models.BoardElement
import com.ifp.whiteboard.domain.models.BoardRect
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

// board -> bitmap for thumbnails and export. main thread only
class BoardImageRenderer(private val measurer: ElementMeasurer) {

    private val renderer = BoardRenderer(measurer)

    // fits the whole board into width x height
    fun renderThumbnail(elements: List<BoardElement>, width: Int, height: Int, background: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(max(1, width), max(1, height), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(background)
        val content = contentBounds(elements) ?: return bitmap

        val padding = THUMBNAIL_PADDING * min(bitmap.width, bitmap.height)
        val scale = min(
            (bitmap.width - 2 * padding) / max(content.width, 1f),
            (bitmap.height - 2 * padding) / max(content.height, 1f),
        )
        canvas.translate(
            (bitmap.width - content.width * scale) / 2f - content.left * scale,
            (bitmap.height - content.height * scale) / 2f - content.top * scale,
        )
        canvas.scale(scale, scale)
        renderer.draw(canvas, elements)
        return bitmap
    }

    // full board incl. stuff drawn off screen. scaled down if huge, null on OOM
    fun renderFullImage(elements: List<BoardElement>, viewWidth: Int, viewHeight: Int, background: Int): Bitmap? {
        var area = BoardRect(0f, 0f, max(1, viewWidth).toFloat(), max(1, viewHeight).toFloat())
        contentBounds(elements)?.let { area = area.union(it.inflate(EXPORT_MARGIN)) }

        val scale = min(1f, sqrt(MAX_EXPORT_PIXELS / (area.width * area.height)))
        val width = max(1, (area.width * scale).roundToInt())
        val height = max(1, (area.height * scale).roundToInt())
        val bitmap = try {
            Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        } catch (e: OutOfMemoryError) {
            return null
        }
        val canvas = Canvas(bitmap)
        canvas.drawColor(background)
        canvas.scale(scale, scale)
        canvas.translate(-area.left, -area.top)
        renderer.draw(canvas, elements)
        return bitmap
    }

    private fun contentBounds(elements: List<BoardElement>): BoardRect? =
        elements.map(measurer::boundsOf).reduceOrNull { total, next -> total.union(next) }

    private companion object {
        const val THUMBNAIL_PADDING = 0.06f
        const val EXPORT_MARGIN = 24f
        // roughly 4K, enough for an 85" panel without running out of memory
        const val MAX_EXPORT_PIXELS = 3840f * 2160f
    }
}
