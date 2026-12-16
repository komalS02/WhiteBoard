package com.ifp.whiteboard.presentation.common

import android.os.Handler
import java.util.concurrent.Executor

// runs work in background, posts result back to main thread
class TaskRunner(
    private val executor: Executor,
    private val mainHandler: Handler,
) {
    fun <T> run(task: () -> T, onSuccess: (T) -> Unit, onError: (Throwable) -> Unit) {
        executor.execute {
            val result = runCatching(task)
            mainHandler.post { result.fold(onSuccess, onError) }
        }
    }
}
