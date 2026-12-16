package com.ifp.whiteboard.domain.models

// Base for everything on the board. Immutable on purpose (makes undo and
// background saving easy). Colors are ARGB ints, sizes in board px.
sealed class BoardElement {
    abstract val id: Long
    abstract val color: Int

    // eraser marks on this element, they move along with it
    abstract val erasures: List<EraseMark>

    abstract fun withId(id: Long): BoardElement
    abstract fun withColor(color: Int): BoardElement
    abstract fun withErasure(mark: EraseMark): BoardElement
    abstract fun movedBy(dx: Float, dy: Float): BoardElement
}

// pen stroke, points is never empty
data class StrokeElement(
    override val id: Long,
    val points: List<Point>,
    override val color: Int,
    val width: Float,
    override val erasures: List<EraseMark> = emptyList(),
) : BoardElement() {

    override fun withId(id: Long) = copy(id = id)
    override fun withColor(color: Int) = copy(color = color)
    override fun withErasure(mark: EraseMark) = copy(erasures = erasures + mark)
    override fun movedBy(dx: Float, dy: Float) = copy(
        points = points.map { it.offset(dx, dy) },
        erasures = erasures.map { it.movedBy(dx, dy) },
    )
}

// rect / circle / line / polygon.
// for lines start/end are the ends, for others it's the bounding box corners
data class ShapeElement(
    override val id: Long,
    val type: ShapeType,
    val start: Point,
    val end: Point,
    override val color: Int,
    val width: Float,
    val sides: Int = DEFAULT_POLYGON_SIDES,
    override val erasures: List<EraseMark> = emptyList(),
) : BoardElement() {

    override fun withId(id: Long) = copy(id = id)
    override fun withColor(color: Int) = copy(color = color)
    override fun withErasure(mark: EraseMark) = copy(erasures = erasures + mark)
    override fun movedBy(dx: Float, dy: Float) = copy(
        start = start.offset(dx, dy),
        end = end.offset(dx, dy),
        erasures = erasures.map { it.movedBy(dx, dy) },
    )

    companion object {
        const val MIN_POLYGON_SIDES = 4
        const val MAX_POLYGON_SIDES = 12
        const val DEFAULT_POLYGON_SIDES = 5
    }
}

// position = top left, size = font size in board px
data class TextElement(
    override val id: Long,
    val text: String,
    val position: Point,
    override val color: Int,
    val size: Float,
    override val erasures: List<EraseMark> = emptyList(),
) : BoardElement() {

    override fun withId(id: Long) = copy(id = id)
    override fun withColor(color: Int) = copy(color = color)
    override fun withErasure(mark: EraseMark) = copy(erasures = erasures + mark)
    override fun movedBy(dx: Float, dy: Float) = copy(
        position = position.offset(dx, dy),
        erasures = erasures.map { it.movedBy(dx, dy) },
    )
}
