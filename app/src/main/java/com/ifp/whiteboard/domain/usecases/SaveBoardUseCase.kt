package com.ifp.whiteboard.domain.usecases

import com.ifp.whiteboard.domain.models.Board
import com.ifp.whiteboard.domain.repository.WhiteboardRepository

// blocking, returns the file name
class SaveBoardUseCase(private val repository: WhiteboardRepository) {

    operator fun invoke(board: Board): String = repository.save(board)
}
