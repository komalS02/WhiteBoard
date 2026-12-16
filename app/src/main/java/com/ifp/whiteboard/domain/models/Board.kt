package com.ifp.whiteboard.domain.models

// elements are in draw order, last one is on top
data class Board(val elements: List<BoardElement>)

// board + the file it came from
data class SavedBoard(val fileName: String, val board: Board, val lastModified: Long)
