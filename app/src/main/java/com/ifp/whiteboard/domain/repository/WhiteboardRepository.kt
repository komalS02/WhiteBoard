package com.ifp.whiteboard.domain.repository

import com.ifp.whiteboard.domain.models.Board
import com.ifp.whiteboard.domain.models.SavedBoard

// blocking, don't call on main thread
interface WhiteboardRepository {

    // returns the file name it got saved as
    fun save(board: Board): String

    // newest first, files that fail to load are skipped
    fun getSavedBoards(): List<SavedBoard>
}
