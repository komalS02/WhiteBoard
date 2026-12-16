package com.ifp.whiteboard.domain.usecases

import com.ifp.whiteboard.domain.repository.ImageRepository

// blocking, returns the file name
class ExportImageUseCase(private val repository: ImageRepository) {

    operator fun invoke(pngBytes: ByteArray): String = repository.savePng(pngBytes)
}
