package com.ifp.whiteboard.presentation.rendering

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import com.ifp.whiteboard.domain.editing.ElementMeasurer
import com.ifp.whiteboard.domain.editing.ShapeGeometry
import com.ifp.whiteboard.domain.models.BoardElement
import com.ifp.whiteboard.domain.models.BoardRect
import com.ifp.whiteboard.domain.models.EraseMark
import com.ifp.whiteboard.domain.models.ShapeElement
import com.ifp.whiteboard.domain.models.ShapeType
import com.ifp.whiteboard.domain.models.StrokeElement
import com.ifp.whiteboard.domain.models.TextElement

// Draws elements on a Canvas. Same code for the live view, thumbnails and PNG export.
//
// Eraser: an element with erase marks goes into its own layer and the marks are drawn
// with CLEAR on top, so only that element gets cut and the background stays.
// Paths are cached per element instance (elements are immutable so that's safe).
class BoardRenderer(private val measurer: ElementMeasurer) {

    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val erasePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
    }
    private val rect = RectF()
    private val cache = HashMap<Long, Entry>()

    private class Entry(
        val element: BoardElement,
        val bounds: BoardRect,
        val contentPath: Path?,
        val erasePaths: List<Path?>,
    )

    // override = move/resize preview, liveErase = eraser drag in progress
    fun draw(
        canvas: Canvas,
        elements: List<BoardElement>,
        override: BoardElement? = null,
        liveErase: EraseMark? = null,
    ) {
        val liveArea = liveErase?.bounds()
        val livePath = liveErase?.let { PathFactory.smooth(it.points) }
        for (element in elements) {
            val entry = if (override != null && override.id == element.id) {
                buildEntry(override)
            } else {
                cachedEntry(element)
            }
            val touchesLiveErase = liveArea != null && entry.bounds.intersects(liveArea)
            drawEntry(canvas, entry, if (touchesLiveErase) liveErase else null, livePath)
        }
        pruneCache(elements)
    }

    // for stuff not on the board yet, like a stroke in progress
    fun drawPreview(canvas: Canvas, element: BoardElement) {
        drawEntry(canvas, buildEntry(element), null, null)
    }

    private fun drawEntry(canvas: Canvas, entry: Entry, liveErase: EraseMark?, livePath: Path?) {
        val element = entry.element
        if (element.erasures.isEmpty() && liveErase == null) {
            drawContent(canvas, entry)
            return
        }
        val layer = entry.bounds.inflate(LAYER_MARGIN)
        val saveCount = canvas.saveLayer(layer.left, layer.top, layer.right, layer.bottom, null)
        drawContent(canvas, entry)
        element.erasures.forEachIndexed { index, mark -> drawErase(canvas, mark, entry.erasePaths[index]) }
        if (liveErase != null) drawErase(canvas, liveErase, livePath)
        canvas.restoreToCount(saveCount)
    }

    private fun drawContent(canvas: Canvas, entry: Entry) {
        when (val element = entry.element) {
            is StrokeElement -> {
                strokePaint.color = element.color
                strokePaint.strokeWidth = element.width
                val path = entry.contentPath
                if (path == null) {
                    canvas.drawPoint(element.points[0].x, element.points[0].y, strokePaint)
                } else {
                    canvas.drawPath(path, strokePaint)
                }
            }
            is ShapeElement -> drawShape(canvas, element, entry.contentPath)
            is TextElement -> drawText(canvas, element)
        }
    }

    private fun drawShape(canvas: Canvas, shape: ShapeElement, polygonPath: Path?) {
        strokePaint.color = shape.color
        strokePaint.strokeWidth = shape.width
        val bounds = BoardRect.of(shape.start, shape.end)
        rect.set(bounds.left, bounds.top, bounds.right, bounds.bottom)
        when (shape.type) {
            ShapeType.RECTANGLE -> canvas.drawRect(rect, strokePaint)
            ShapeType.CIRCLE -> canvas.drawOval(rect, strokePaint)
            ShapeType.LINE -> canvas.drawLine(shape.start.x, shape.start.y, shape.end.x, shape.end.y, strokePaint)
            ShapeType.POLYGON -> polygonPath?.let { canvas.drawPath(it, strokePaint) }
        }
    }

    private fun drawText(canvas: Canvas, text: TextElement) {
        TextStyle.apply(textPaint, text.size)
        textPaint.color = text.color
        val lineHeight = textPaint.fontSpacing
        val firstBaseline = text.position.y - textPaint.ascent()
        TextStyle.lines(text.text).forEachIndexed { index, line ->
            canvas.drawText(line, text.position.x, firstBaseline + index * lineHeight, textPaint)
        }
    }

    private fun drawErase(canvas: Canvas, mark: EraseMark, path: Path?) {
        if (mark.points.isEmpty()) return
        erasePaint.strokeWidth = mark.width
        if (path == null) {
            canvas.drawPoint(mark.points[0].x, mark.points[0].y, erasePaint)
        } else {
            canvas.drawPath(path, erasePaint)
        }
    }

    private fun cachedEntry(element: BoardElement): Entry {
        val cached = cache[element.id]
        if (cached != null && cached.element === element) return cached
        return buildEntry(element).also { cache[element.id] = it }
    }

    private fun buildEntry(element: BoardElement): Entry {
        val contentPath = when (element) {
            is StrokeElement -> PathFactory.smooth(element.points)
            is ShapeElement -> if (element.type == ShapeType.POLYGON) {
                PathFactory.closedPolygon(
                    ShapeGeometry.polygonVertices(BoardRect.of(element.start, element.end), element.sides)
                )
            } else {
                null
            }
            is TextElement -> null
        }
        return Entry(
            element = element,
            bounds = measurer.boundsOf(element),
            contentPath = contentPath,
            erasePaths = element.erasures.map { PathFactory.smooth(it.points) },
        )
    }

    // drop cache entries for removed elements
    private fun pruneCache(elements: List<BoardElement>) {
        if (cache.size <= elements.size + CACHE_SLACK) return
        val alive = elements.mapTo(HashSet()) { it.id }
        cache.keys.retainAll(alive)
    }

    private companion object {
        // bit of padding so antialiased edges don't get clipped
        const val LAYER_MARGIN = 2f
        const val CACHE_SLACK = 64
    }
}
