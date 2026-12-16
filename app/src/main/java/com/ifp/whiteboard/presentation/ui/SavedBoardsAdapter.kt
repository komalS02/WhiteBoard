package com.ifp.whiteboard.presentation.ui

import android.content.Context
import android.graphics.Bitmap
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.ImageView
import android.widget.TextView
import com.ifp.whiteboard.R
import com.ifp.whiteboard.domain.models.SavedBoard
import com.ifp.whiteboard.presentation.rendering.BoardImageRenderer
import java.text.DateFormat
import java.util.Date

// thumbnails get drawn once and cached
class SavedBoardsAdapter(
    private val context: Context,
    private val imageRenderer: BoardImageRenderer,
) : BaseAdapter() {

    private var boards: List<SavedBoard> = emptyList()
    private val thumbnails = HashMap<String, Bitmap>()
    private val thumbnailWidth = context.resources.getDimensionPixelSize(R.dimen.thumbnail_width)
    private val thumbnailHeight = context.resources.getDimensionPixelSize(R.dimen.thumbnail_height)
    private val background = context.getColor(R.color.board_background)
    private val dateFormat = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)

    private class Holder(view: View) {
        val image: ImageView = view.findViewById(R.id.saved_board_image)
        val name: TextView = view.findViewById(R.id.saved_board_name)
        val date: TextView = view.findViewById(R.id.saved_board_date)
    }

    fun submit(newBoards: List<SavedBoard>) {
        boards = newBoards
        notifyDataSetChanged()
    }

    fun clearThumbnails() {
        thumbnails.clear()
    }

    override fun getCount(): Int = boards.size

    override fun getItem(position: Int): SavedBoard = boards[position]

    override fun getItemId(position: Int): Long = position.toLong()

    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        val view = convertView
            ?: LayoutInflater.from(context).inflate(R.layout.item_saved_board, parent, false)
        val holder = view.tag as? Holder ?: Holder(view).also { view.tag = it }
        val saved = boards[position]
        holder.name.text = saved.fileName.removeSuffix(".json")
        holder.date.text = dateFormat.format(Date(saved.lastModified))
        holder.image.setImageBitmap(thumbnailFor(saved))
        return view
    }

    private fun thumbnailFor(saved: SavedBoard): Bitmap {
        val key = "${saved.fileName}:${saved.lastModified}"
        return thumbnails.getOrPut(key) {
            imageRenderer.renderThumbnail(saved.board.elements, thumbnailWidth, thumbnailHeight, background)
        }
    }
}
