package com.ifp.whiteboard.domain.repository

// blocking, don't call on main thread
interface ImageRepository {

    // bytes are already png encoded, returns the file name
    fun savePng(bytes: ByteArray): String
}
