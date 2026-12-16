package com.ifp.whiteboard.presentation.ui

import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.app.Dialog
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.WindowInsets
import android.widget.Toast
import android.window.OnBackInvokedDispatcher
import com.ifp.whiteboard.R
import com.ifp.whiteboard.WhiteboardApplication
import com.ifp.whiteboard.domain.models.BoardElement
import com.ifp.whiteboard.domain.models.EraseMark
import com.ifp.whiteboard.domain.models.Point
import com.ifp.whiteboard.domain.models.ShapeType
import com.ifp.whiteboard.domain.models.TextElement
import com.ifp.whiteboard.presentation.common.Disposable
import com.ifp.whiteboard.presentation.rendering.BoardImageRenderer
import com.ifp.whiteboard.presentation.rendering.PaintElementMeasurer
import com.ifp.whiteboard.presentation.viewmodels.Tool
import com.ifp.whiteboard.presentation.viewmodels.UiMessage
import com.ifp.whiteboard.presentation.viewmodels.WhiteboardUiState
import com.ifp.whiteboard.presentation.viewmodels.WhiteboardViewModel
import com.ifp.whiteboard.presentation.views.WhiteboardView

// Main screen - just glue between the views and the ViewModel, no board logic here.
class MainActivity : Activity(), WhiteboardView.Listener, ToolbarController.Callbacks {

    private lateinit var viewModel: WhiteboardViewModel
    private lateinit var whiteboardView: WhiteboardView
    private lateinit var toolbar: ToolbarController
    private lateinit var imageRenderer: BoardImageRenderer
    private val subscriptions = ArrayList<Disposable>()
    private var dialog: Dialog? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        applySystemBarInsets()

        // Reuse the ViewModel kept across a configuration change, or make a new one.
        viewModel = lastNonConfigurationInstance as? WhiteboardViewModel
            ?: (application as WhiteboardApplication).container.createWhiteboardViewModel()
        imageRenderer = BoardImageRenderer(PaintElementMeasurer())

        whiteboardView = findViewById(R.id.whiteboard_view)
        whiteboardView.listener = this
        findViewById<View>(R.id.board_container).clipToOutline = true
        toolbar = ToolbarController(findViewById(R.id.root), viewModel, this)
        whiteboardView.onZoomChanged = toolbar::showZoom

        subscriptions += viewModel.state.observe(::render)
        subscriptions += viewModel.messages.observe { event -> event?.consume()?.let(::showMessage) }
        registerBackHandler()
    }

    override fun onRetainNonConfigurationInstance(): Any = viewModel

    override fun onDestroy() {
        subscriptions.forEach { it.dispose() }
        subscriptions.clear()
        dialog?.dismiss()
        dialog = null
        whiteboardView.listener = null
        whiteboardView.onZoomChanged = null
        if (!isChangingConfigurations) viewModel.onCleared()
        super.onDestroy()
    }

    private fun render(state: WhiteboardUiState) {
        whiteboardView.render(state)
        toolbar.render(state)
    }

    // WhiteboardView.Listener
    override fun onStrokeDrawn(points: List<Point>) = viewModel.addStroke(points)

    override fun onEraseDrawn(mark: EraseMark) = viewModel.erase(mark)

    override fun onShapeDrawn(type: ShapeType, start: Point, end: Point) = viewModel.addShape(type, start, end)

    override fun onElementTapped(element: BoardElement?) = viewModel.selectElement(element?.id)

    override fun onElementMoved(id: Long, dx: Float, dy: Float) = viewModel.moveElement(id, dx, dy)

    override fun onElementResized(id: Long, corner: Point) = viewModel.resizeElement(id, corner)

    override fun onElementLongPressed(element: BoardElement) {
        // same as picking the Select tool and tapping the item
        viewModel.selectTool(Tool.SELECT)
        viewModel.selectElement(element.id)
    }

    override fun onTextTapped(position: Point, existing: TextElement?) {
        if (existing == null) {
            showAddTextDialog(position, centered = false)
        } else {
            // highlight it while the dialog is open, drop the selection after so a later
            // color pick doesn't recolor it by accident
            viewModel.selectElement(existing.id)
            val editDialog = TextInputDialog.create(
                activity = this,
                initialText = existing.text,
                initialSize = viewModel.textSizeOf(existing),
                onDone = { text, size -> viewModel.updateText(existing.id, text, size) },
                onDelete = { viewModel.deleteElement(existing.id) },
            )
            editDialog.setOnDismissListener {
                if (viewModel.state.value.tool == Tool.TEXT) viewModel.selectElement(null)
            }
            showDialog(editDialog)
        }
    }

    // ToolbarController.Callbacks
    override fun onSaveClicked() = viewModel.save()

    override fun onOpenClicked() {
        showDialog(SavedBoardsDialog.create(this, viewModel.savedBoards, imageRenderer, viewModel::openBoard))
        viewModel.refreshSavedBoards()
    }

    override fun onExportClicked() {
        val elements = viewModel.state.value.elements
        if (elements.isEmpty()) return
        val bitmap = imageRenderer.renderFullImage(
            elements, whiteboardView.width, whiteboardView.height, getColor(R.color.board_background)
        )
        if (bitmap == null) viewModel.reportExportFailed() else viewModel.exportPng(bitmap)
    }

    override fun onResetZoomClicked() {
        whiteboardView.resetZoom()
        // small note so it's clear what the button did
        Toast.makeText(this, R.string.message_zoom_reset, Toast.LENGTH_SHORT).show()
    }

    // new text goes in the middle of the visible board, move it with Select after
    override fun onTextToolClicked() = showAddTextDialog(whiteboardView.visibleCenter(), centered = true)

    // helpers
    private fun showAddTextDialog(position: Point, centered: Boolean) {
        viewModel.selectElement(null)
        showDialog(
            TextInputDialog.create(
                activity = this,
                initialText = "",
                initialSize = viewModel.state.value.textSize,
                onDone = { text, size -> viewModel.addText(position, text, size, centered) },
                onDelete = null,
            )
        )
    }

    private fun showDialog(newDialog: Dialog) {
        dialog?.dismiss()
        dialog = newDialog
        newDialog.show()
    }

    private fun showMessage(message: UiMessage) {
        val text = when (message) {
            is UiMessage.Saved -> getString(R.string.message_saved, message.fileName)
            is UiMessage.Exported -> getString(R.string.message_exported, message.fileName)
            UiMessage.SaveFailed -> getString(R.string.message_save_failed)
            UiMessage.ExportFailed -> getString(R.string.message_export_failed)
            UiMessage.LoadFailed -> getString(R.string.message_load_failed)
        }
        Toast.makeText(this, text, Toast.LENGTH_LONG).show()
    }

    // confirm before throwing away unsaved changes
    private fun handleBack() {
        val state = viewModel.state.value
        if (state.hasUnsavedChanges && state.elements.isNotEmpty()) {
            showDialog(
                AlertDialog.Builder(this)
                    .setTitle(R.string.discard_title)
                    .setMessage(R.string.discard_message)
                    .setPositiveButton(R.string.discard_exit) { _, _ -> finish() }
                    .setNegativeButton(R.string.cancel, null)
                    .create()
            )
        } else {
            finish()
        }
    }

    private fun registerBackHandler() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT) {
                handleBack()
            }
        }
    }

    @SuppressLint("GestureBackNavigation") // Android 13+ uses registerBackHandler() instead.
    @Deprecated("Only used below Android 13; newer versions use OnBackInvokedDispatcher.")
    override fun onBackPressed() {
        handleBack()
    }

    // android 15 draws behind system bars, so add padding
    private fun applySystemBarInsets() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            // Android 15+ always draws edge to edge; older versions need to be asked.
            @Suppress("DEPRECATION")
            window.setDecorFitsSystemWindows(false)
        }
        findViewById<View>(R.id.root).setOnApplyWindowInsetsListener { view, insets ->
            val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            WindowInsets.CONSUMED
        }
    }
}
