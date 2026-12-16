package com.ifp.whiteboard.presentation.ui

import android.graphics.drawable.GradientDrawable
import android.view.View
import android.widget.TextView
import com.ifp.whiteboard.R
import com.ifp.whiteboard.presentation.viewmodels.Thickness
import com.ifp.whiteboard.presentation.viewmodels.Tool
import com.ifp.whiteboard.presentation.viewmodels.WhiteboardUiState
import com.ifp.whiteboard.presentation.viewmodels.WhiteboardViewModel
import kotlin.math.roundToInt

// Hooks up the side tool rail + top bar buttons and keeps their state in sync.
class ToolbarController(
    root: View,
    private val viewModel: WhiteboardViewModel,
    private val callbacks: Callbacks,
) {
    // stuff the activity has to handle itself
    interface Callbacks {
        fun onSaveClicked()
        fun onOpenClicked()
        fun onExportClicked()
        fun onResetZoomClicked()
        fun onTextToolClicked()
    }

    private val context = root.context

    private val toolButtons: Map<Tool, View> = mapOf(
        Tool.SELECT to root.findViewById(R.id.tool_select),
        Tool.PEN to root.findViewById(R.id.tool_pen),
        Tool.ERASER to root.findViewById(R.id.tool_eraser),
        Tool.TEXT to root.findViewById(R.id.tool_text),
        Tool.RECTANGLE to root.findViewById(R.id.tool_rectangle),
        Tool.CIRCLE to root.findViewById(R.id.tool_circle),
        Tool.LINE to root.findViewById(R.id.tool_line),
        Tool.POLYGON to root.findViewById(R.id.tool_polygon),
    )
    private val thicknessButtons: Map<Thickness, View> = mapOf(
        Thickness.THIN to root.findViewById(R.id.width_thin),
        Thickness.MEDIUM to root.findViewById(R.id.width_medium),
        Thickness.THICK to root.findViewById(R.id.width_thick),
    )
    private val swatches: List<Pair<View, Int>> = listOf(
        R.id.color_black to R.color.palette_black,
        R.id.color_red to R.color.palette_red,
        R.id.color_blue to R.color.palette_blue,
        R.id.color_green to R.color.palette_green,
        R.id.color_orange to R.color.palette_orange,
        R.id.color_purple to R.color.palette_purple,
    ).map { (viewId, colorId) -> root.findViewById<View>(viewId) to context.getColor(colorId) }

    private val polygonSides: TextView = root.findViewById(R.id.polygon_sides)
    private val undo: View = root.findViewById(R.id.action_undo)
    private val redo: View = root.findViewById(R.id.action_redo)
    private val delete: View = root.findViewById(R.id.action_delete)
    private val clear: View = root.findViewById(R.id.action_clear)
    private val resetZoom: View = root.findViewById(R.id.action_reset_zoom)
    private val zoomLevel: TextView = root.findViewById(R.id.zoom_level)
    private val open: View = root.findViewById(R.id.action_open)
    private val save: View = root.findViewById(R.id.action_save)
    private val export: View = root.findViewById(R.id.action_export)

    private val swatchRing = context.resources.getDimension(R.dimen.swatch_ring)
    private val swatchBorder = context.resources.getDimension(R.dimen.swatch_border)
    private var shownColor: Int? = null

    init {
        toolButtons.forEach { (tool, button) ->
            button.setOnClickListener {
                viewModel.selectTool(tool)
                // text tool opens the dialog straight away, no need to tap the board first
                if (tool == Tool.TEXT) callbacks.onTextToolClicked()
            }
        }
        thicknessButtons.forEach { (thickness, button) ->
            button.setOnClickListener { viewModel.selectThickness(thickness) }
        }
        swatches.forEach { (swatch, color) -> swatch.setOnClickListener { viewModel.selectColor(color) } }
        polygonSides.setOnClickListener { viewModel.cyclePolygonSides() }
        undo.setOnClickListener { viewModel.undo() }
        redo.setOnClickListener { viewModel.redo() }
        delete.setOnClickListener { viewModel.deleteSelected() }
        clear.setOnClickListener { viewModel.clearBoard() }
        resetZoom.setOnClickListener { callbacks.onResetZoomClicked() }
        showZoom(1f)
        open.setOnClickListener { callbacks.onOpenClicked() }
        save.setOnClickListener { callbacks.onSaveClicked() }
        export.setOnClickListener { callbacks.onExportClicked() }
    }

    fun render(state: WhiteboardUiState) {
        toolButtons.forEach { (tool, button) -> button.isSelected = tool == state.tool }
        thicknessButtons.forEach { (thickness, button) -> button.isSelected = thickness == state.thickness }
        if (shownColor != state.color) {
            shownColor = state.color
            swatches.forEach { (swatch, color) -> swatch.background = swatchDrawable(color, color == state.color) }
        }

        polygonSides.visibility = if (state.tool == Tool.POLYGON) View.VISIBLE else View.GONE
        polygonSides.text = context.getString(R.string.polygon_sides, state.polygonSides)

        val hasContent = state.elements.isNotEmpty()
        undo.isEnabled = state.canUndo
        redo.isEnabled = state.canRedo
        delete.isEnabled = state.selectedId != null
        clear.isEnabled = hasContent
        save.isEnabled = hasContent && !state.isBusy
        export.isEnabled = hasContent && !state.isBusy
        open.isEnabled = !state.isBusy
    }

    // label next to Reset shows the current zoom (135%, 60%...)
    fun showZoom(scale: Float) {
        val percent = (scale * 100).roundToInt()
        zoomLevel.text = context.getString(R.string.zoom_percent, percent)
        // nothing to reset when we're already at 100%
        resetZoom.isEnabled = percent != 100
    }

    private fun swatchDrawable(color: Int, selected: Boolean) = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(color)
        if (selected) {
            setStroke(swatchRing.toInt(), context.getColor(R.color.accent))
        } else {
            setStroke(swatchBorder.toInt(), context.getColor(R.color.swatch_border))
        }
    }

}
