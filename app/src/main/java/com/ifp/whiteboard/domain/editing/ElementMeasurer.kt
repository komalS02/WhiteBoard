package com.ifp.whiteboard.domain.editing

import com.ifp.whiteboard.domain.models.BoardElement
import com.ifp.whiteboard.domain.models.BoardRect

// Bounds of an element incl. stroke width. Text needs real font metrics,
// so the actual impl is in presentation.
interface ElementMeasurer {
    fun boundsOf(element: BoardElement): BoardRect
}
