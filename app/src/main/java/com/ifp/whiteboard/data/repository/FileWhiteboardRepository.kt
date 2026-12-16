package com.ifp.whiteboard.data.repository

import android.util.Log
import com.ifp.whiteboard.data.services.BoardJsonSerializer
import com.ifp.whiteboard.data.services.FileStorage
import com.ifp.whiteboard.data.services.SampleBoardInstaller
import com.ifp.whiteboard.data.services.TimestampFileNamer
import com.ifp.whiteboard.domain.models.Board
import com.ifp.whiteboard.domain.models.SavedBoard
import com.ifp.whiteboard.domain.repository.WhiteboardRepository
import org.json.JSONException
import java.io.IOException

// boards are saved as json files in the app folder
class FileWhiteboardRepository(
    private val storage: FileStorage,
    private val serializer: BoardJsonSerializer,
    private val namer: TimestampFileNamer,
    private val sampleInstaller: SampleBoardInstaller,
) : WhiteboardRepository {

    override fun save(board: Board): String {
        val fileName = namer.newName(EXTENSION)
        storage.write(fileName, serializer.toJson(board).toByteArray(Charsets.UTF_8))
        return fileName
    }

    override fun getSavedBoards(): List<SavedBoard> {
        sampleInstaller.installIfNeeded()
        return storage.list(EXTENSION).mapNotNull { file ->
            try {
                SavedBoard(file.name, serializer.fromJson(storage.read(file)), file.lastModified())
            } catch (e: JSONException) {
                Log.w(TAG, "Skipping unreadable whiteboard ${file.name}", e)
                null
            } catch (e: IOException) {
                Log.w(TAG, "Skipping unreadable whiteboard ${file.name}", e)
                null
            }
        }
    }

    private companion object {
        const val EXTENSION = "json"
        const val TAG = "WhiteboardRepository"
    }
}
