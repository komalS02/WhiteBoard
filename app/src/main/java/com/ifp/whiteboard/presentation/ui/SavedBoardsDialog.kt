package com.ifp.whiteboard.presentation.ui

import android.app.Activity
import android.app.AlertDialog
import android.view.View
import android.view.ViewGroup
import android.widget.GridView
import com.ifp.whiteboard.R
import com.ifp.whiteboard.domain.models.SavedBoard
import com.ifp.whiteboard.presentation.common.Disposable
import com.ifp.whiteboard.presentation.rendering.BoardImageRenderer
import com.ifp.whiteboard.presentation.viewmodels.SavedBoardsState
import com.ifp.whiteboard.presentation.common.ObservableValue

// "Open" dialog with a grid of saved boards
object SavedBoardsDialog {

    fun create(
        activity: Activity,
        savedBoards: ObservableValue<SavedBoardsState>,
        imageRenderer: BoardImageRenderer,
        onBoardChosen: (SavedBoard) -> Unit,
    ): AlertDialog {
        val view = activity.layoutInflater.inflate(R.layout.dialog_saved_boards, null)
        val grid = view.findViewById<GridView>(R.id.saved_boards_grid)
        val progress = view.findViewById<View>(R.id.saved_boards_progress)
        val empty = view.findViewById<View>(R.id.saved_boards_empty)
        val adapter = SavedBoardsAdapter(activity, imageRenderer)
        grid.adapter = adapter

        val dialog = AlertDialog.Builder(activity)
            .setTitle(R.string.open_title)
            .setView(view)
            .setNegativeButton(R.string.cancel, null)
            .create()

        grid.setOnItemClickListener { _, _, position, _ ->
            onBoardChosen(adapter.getItem(position))
            dialog.dismiss()
        }

        var subscription: Disposable? = null
        dialog.setOnShowListener {
            // Use most of the screen on large panels; the grid adds columns to fit.
            val width = (activity.resources.displayMetrics.widthPixels * WIDTH_FRACTION).toInt()
            dialog.window?.setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT)
            subscription = savedBoards.observe { state ->
                adapter.submit(state.boards)
                progress.visibility = if (state.isLoading && state.boards.isEmpty()) View.VISIBLE else View.GONE
                empty.visibility = if (!state.isLoading && state.boards.isEmpty()) View.VISIBLE else View.GONE
            }
        }
        dialog.setOnDismissListener {
            subscription?.dispose()
            subscription = null
            adapter.clearThumbnails()
        }
        return dialog
    }

    private const val WIDTH_FRACTION = 0.8f
}
