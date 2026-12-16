package com.ifp.whiteboard.di

import android.content.Context
import android.os.Environment
import android.os.Handler
import android.os.Looper
import com.ifp.whiteboard.R
import com.ifp.whiteboard.data.repository.FileImageRepository
import com.ifp.whiteboard.data.repository.FileWhiteboardRepository
import com.ifp.whiteboard.data.services.BoardJsonSerializer
import com.ifp.whiteboard.data.services.FileStorage
import com.ifp.whiteboard.data.services.SampleBoardInstaller
import com.ifp.whiteboard.data.services.TimestampFileNamer
import com.ifp.whiteboard.domain.editing.BoardEditor
import com.ifp.whiteboard.domain.repository.ImageRepository
import com.ifp.whiteboard.domain.repository.WhiteboardRepository
import com.ifp.whiteboard.domain.usecases.ExportImageUseCase
import com.ifp.whiteboard.domain.usecases.GetSavedBoardsUseCase
import com.ifp.whiteboard.domain.usecases.SaveBoardUseCase
import com.ifp.whiteboard.presentation.common.TaskRunner
import com.ifp.whiteboard.presentation.rendering.PaintElementMeasurer
import com.ifp.whiteboard.presentation.viewmodels.WhiteboardViewModel
import java.io.File
import java.util.concurrent.Executors

// Simple manual DI. Everything gets created and wired up here.
class AppContainer(context: Context) {

    private val appContext = context.applicationContext

    // single thread so saves/loads happen in order
    private val taskRunner = TaskRunner(Executors.newSingleThreadExecutor(), Handler(Looper.getMainLooper()))

    // external app folder (easy to pull over adb, no permission), internal if it's not there
    private val boardStorage = FileStorage {
        appContext.getExternalFilesDir(null)?.let { File(it, BOARDS_FOLDER) }
            ?: File(appContext.filesDir, BOARDS_FOLDER)
    }
    private val imageStorage = FileStorage {
        appContext.getExternalFilesDir(Environment.DIRECTORY_PICTURES)
            ?: File(appContext.filesDir, IMAGES_FOLDER)
    }

    private val fileNamer = TimestampFileNamer()

    private val whiteboardRepository: WhiteboardRepository = FileWhiteboardRepository(
        storage = boardStorage,
        serializer = BoardJsonSerializer(),
        namer = fileNamer,
        sampleInstaller = SampleBoardInstaller(appContext.assets, boardStorage),
    )
    private val imageRepository: ImageRepository = FileImageRepository(imageStorage, fileNamer)

    fun createWhiteboardViewModel(): WhiteboardViewModel = WhiteboardViewModel(
        editor = BoardEditor(PaintElementMeasurer()),
        saveBoard = SaveBoardUseCase(whiteboardRepository),
        getSavedBoards = GetSavedBoardsUseCase(whiteboardRepository),
        exportImage = ExportImageUseCase(imageRepository),
        taskRunner = taskRunner,
        density = appContext.resources.displayMetrics.density,
        defaultColor = appContext.getColor(R.color.palette_black),
    )

    private companion object {
        const val BOARDS_FOLDER = "whiteboards"
        const val IMAGES_FOLDER = "exports"
    }
}
