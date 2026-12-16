package com.ifp.whiteboard.data.repository

import com.ifp.whiteboard.data.services.FileStorage
import com.ifp.whiteboard.data.services.TimestampFileNamer
import com.ifp.whiteboard.domain.repository.ImageRepository

// exported pngs go in the app folder
class FileImageRepository(
    private val storage: FileStorage,
    private val namer: TimestampFileNamer,
) : ImageRepository {

    override fun savePng(bytes: ByteArray): String {
        val fileName = namer.newName("png")
        storage.write(fileName, bytes)
        return fileName
    }
}
