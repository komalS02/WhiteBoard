package com.ifp.whiteboard.data.services

import com.ifp.whiteboard.domain.models.Board
import com.ifp.whiteboard.domain.models.BoardElement
import com.ifp.whiteboard.domain.models.EraseMark
import com.ifp.whiteboard.domain.models.Point
import com.ifp.whiteboard.domain.models.ShapeElement
import com.ifp.whiteboard.domain.models.ShapeType
import com.ifp.whiteboard.domain.models.StrokeElement
import com.ifp.whiteboard.domain.models.TextElement
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

// Board <-> JSON (format is in README). Uses Android's built-in org.json.
// Bad entries are just skipped so one broken element doesn't kill the whole file.
class BoardJsonSerializer {

    fun toJson(board: Board): String {
        val strokes = JSONArray()
        val shapes = JSONArray()
        val texts = JSONArray()
        board.elements.forEachIndexed { zIndex, element ->
            val json = when (element) {
                is StrokeElement -> JSONObject()
                    .put(KEY_POINTS, pointsToJson(element.points))
                    .put(KEY_WIDTH, number(element.width))
                is ShapeElement -> JSONObject()
                    .put(KEY_TYPE, element.type.jsonName)
                    .put(KEY_TOP_LEFT, pointToJson(element.start))
                    .put(KEY_BOTTOM_RIGHT, pointToJson(element.end))
                    .put(KEY_WIDTH, number(element.width))
                    .apply { if (element.type == ShapeType.POLYGON) put(KEY_SIDES, element.sides) }
                is TextElement -> JSONObject()
                    .put(KEY_TEXT, element.text)
                    .put(KEY_POSITION, pointToJson(element.position))
                    .put(KEY_SIZE, number(element.size))
            }
            json.put(KEY_COLOR, ColorHex.format(element.color))
            json.put(KEY_Z, zIndex)
            if (element.erasures.isNotEmpty()) json.put(KEY_ERASERS, erasuresToJson(element.erasures))
            when (element) {
                is StrokeElement -> strokes.put(json)
                is ShapeElement -> shapes.put(json)
                is TextElement -> texts.put(json)
            }
        }
        return JSONObject()
            .put(KEY_VERSION, FORMAT_VERSION)
            .put(KEY_STROKES, strokes)
            .put(KEY_SHAPES, shapes)
            .put(KEY_TEXTS, texts)
            .toString()
    }

    // throws JSONException if it's not valid json at all
    fun fromJson(json: String): Board {
        val root = JSONObject(json)
        val entries = ArrayList<Entry>()
        readArray(root, KEY_STROKES) { readStroke(it) }.let(entries::addAll)
        readArray(root, KEY_SHAPES) { readShape(it) }.let(entries::addAll)
        readArray(root, KEY_TEXTS) { readText(it) }.let(entries::addAll)

        // Restore drawing order; entries without "z" go on top, in file order.
        val ordered = entries
            .withIndex()
            .sortedWith(compareBy({ it.value.z ?: Int.MAX_VALUE }, { it.index }))
            .mapIndexed { index, item -> item.value.element.withId(index + 1L) }
        return Board(ordered)
    }

    // reading
    private class Entry(val z: Int?, val element: BoardElement)

    private fun readArray(root: JSONObject, key: String, read: (JSONObject) -> BoardElement?): List<Entry> {
        val array = root.optJSONArray(key) ?: return emptyList()
        val result = ArrayList<Entry>(array.length())
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            val element = read(item) ?: continue
            val z = if (item.has(KEY_Z)) item.optInt(KEY_Z, -1).takeIf { it >= 0 } else null
            result += Entry(z, element)
        }
        return result
    }

    private fun readStroke(json: JSONObject): StrokeElement? {
        val points = readPoints(json.optJSONArray(KEY_POINTS))
        if (points.isEmpty()) return null
        return StrokeElement(
            id = 0,
            points = points,
            color = readColor(json),
            width = readPositive(json, KEY_WIDTH, DEFAULT_STROKE_WIDTH),
            erasures = readErasures(json),
        )
    }

    private fun readShape(json: JSONObject): ShapeElement? {
        val type = ShapeType.fromJsonName(json.optString(KEY_TYPE)) ?: return null
        val start = readPoint(json.optJSONArray(KEY_TOP_LEFT)) ?: return null
        val end = readPoint(json.optJSONArray(KEY_BOTTOM_RIGHT)) ?: return null
        val sides = json.optInt(KEY_SIDES, ShapeElement.DEFAULT_POLYGON_SIDES)
            .coerceIn(ShapeElement.MIN_POLYGON_SIDES, ShapeElement.MAX_POLYGON_SIDES)
        return ShapeElement(
            id = 0,
            type = type,
            start = start,
            end = end,
            color = readColor(json),
            width = readPositive(json, KEY_WIDTH, DEFAULT_STROKE_WIDTH),
            sides = sides,
            erasures = readErasures(json),
        )
    }

    private fun readText(json: JSONObject): TextElement? {
        val text = json.optString(KEY_TEXT, "")
        if (text.isEmpty()) return null
        val position = readPoint(json.optJSONArray(KEY_POSITION)) ?: return null
        return TextElement(
            id = 0,
            text = text,
            position = position,
            color = readColor(json),
            size = readPositive(json, KEY_SIZE, DEFAULT_TEXT_SIZE),
            erasures = readErasures(json),
        )
    }

    private fun readErasures(json: JSONObject): List<EraseMark> {
        val array = json.optJSONArray(KEY_ERASERS) ?: return emptyList()
        val marks = ArrayList<EraseMark>(array.length())
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            val points = readPoints(item.optJSONArray(KEY_POINTS))
            if (points.isEmpty()) continue
            marks += EraseMark(points, readPositive(item, KEY_WIDTH, DEFAULT_ERASER_WIDTH))
        }
        return marks
    }

    private fun readPoints(array: JSONArray?): List<Point> {
        if (array == null) return emptyList()
        val points = ArrayList<Point>(array.length())
        for (index in 0 until array.length()) {
            readPoint(array.optJSONArray(index))?.let(points::add)
        }
        return points
    }

    private fun readPoint(array: JSONArray?): Point? {
        if (array == null || array.length() < 2) return null
        val x = array.optDouble(0)
        val y = array.optDouble(1)
        if (!x.isFinite() || !y.isFinite()) return null
        return Point(x.toFloat(), y.toFloat())
    }

    private fun readColor(json: JSONObject): Int = ColorHex.parse(json.optString(KEY_COLOR), DEFAULT_COLOR)

    private fun readPositive(json: JSONObject, key: String, fallback: Float): Float {
        val value = json.optDouble(key, fallback.toDouble())
        return if (value.isFinite() && value > 0) value.toFloat() else fallback
    }

    // writing
    private fun erasuresToJson(marks: List<EraseMark>): JSONArray {
        val array = JSONArray()
        marks.forEach { mark ->
            array.put(JSONObject().put(KEY_POINTS, pointsToJson(mark.points)).put(KEY_WIDTH, number(mark.width)))
        }
        return array
    }

    private fun pointsToJson(points: List<Point>): JSONArray {
        val array = JSONArray()
        points.forEach { array.put(pointToJson(it)) }
        return array
    }

    private fun pointToJson(point: Point): JSONArray = JSONArray().put(number(point.x)).put(number(point.y))

    // write 12 instead of 12.0, otherwise 1 decimal - keeps files smaller
    private fun number(value: Float): Number {
        if (!value.isFinite()) return 0
        val rounded = (value * 10f).roundToInt() / 10.0
        return if (rounded % 1.0 == 0.0) rounded.toInt() else rounded
    }

    companion object {
        const val FORMAT_VERSION = 1

        private const val KEY_VERSION = "version"
        private const val KEY_STROKES = "strokes"
        private const val KEY_SHAPES = "shapes"
        private const val KEY_TEXTS = "texts"
        private const val KEY_POINTS = "points"
        private const val KEY_COLOR = "color"
        private const val KEY_WIDTH = "width"
        private const val KEY_TYPE = "type"
        private const val KEY_TOP_LEFT = "topLeft"
        private const val KEY_BOTTOM_RIGHT = "bottomRight"
        private const val KEY_SIDES = "sides"
        private const val KEY_TEXT = "text"
        private const val KEY_POSITION = "position"
        private const val KEY_SIZE = "size"
        private const val KEY_Z = "z"
        private const val KEY_ERASERS = "erasers"

        private const val DEFAULT_COLOR = 0xFF000000.toInt()
        private const val DEFAULT_STROKE_WIDTH = 4f
        private const val DEFAULT_ERASER_WIDTH = 40f
        private const val DEFAULT_TEXT_SIZE = 24f
    }
}
