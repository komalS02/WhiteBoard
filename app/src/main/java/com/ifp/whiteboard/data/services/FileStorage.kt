package com.ifp.whiteboard.data.services

import java.io.File
import java.io.IOException

// folder is fetched on every call because external storage can disappear (see AppContainer)
class FileStorage(private val directoryProvider: () -> File) {

    // write to a tmp file first so a crash can't leave a half written file
    fun write(fileName: String, bytes: ByteArray) {
        val directory = ensureDirectory()
        val target = File(directory, fileName)
        val temporary = File(directory, "$fileName.tmp")
        temporary.writeBytes(bytes)
        if (!temporary.renameTo(target)) {
            target.delete()
            if (!temporary.renameTo(target)) {
                temporary.delete()
                throw IOException("Could not write $fileName")
            }
        }
    }

    fun read(file: File): String = file.readText(Charsets.UTF_8)

    fun exists(fileName: String): Boolean = File(directoryProvider(), fileName).isFile

    // all files with this extension, newest first
    fun list(extension: String): List<File> {
        val files = directoryProvider().listFiles() ?: return emptyList()
        return files
            .filter { it.isFile && it.name.endsWith(".$extension", ignoreCase = true) }
            .sortedWith(compareByDescending<File> { it.lastModified() }.thenByDescending { it.name })
    }

    private fun ensureDirectory(): File {
        val directory = directoryProvider()
        if (!directory.isDirectory && !directory.mkdirs()) {
            throw IOException("Could not create folder ${directory.absolutePath}")
        }
        return directory
    }
}
