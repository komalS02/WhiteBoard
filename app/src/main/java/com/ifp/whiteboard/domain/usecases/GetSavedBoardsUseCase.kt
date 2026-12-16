package com.ifp.whiteboard.domain.usecases

import com.ifp.whiteboard.domain.models.SavedBoard
import com.ifp.whiteboard.domain.repository.WhiteboardRepository

// blocking
class GetSavedBoardsUseCase(private val repository: WhiteboardRepository) {

    operator fun invoke(): List<SavedBoard> = repository.getSavedBoards()
}
