package com.ifp.whiteboard.data.services

import android.content.res.AssetManager
import android.util.Log
import java.io.IOException

// copies assets/samples into the save folder so a fresh install has something to open.
// won't overwrite existing files
class SampleBoardInstaller(
    private val assets: AssetManager,
    private val storage: FileStorage,
) {
    @Volatile
    private var done = false

    fun installIfNeeded() {
        if (done) return
        try {
            val names = assets.list(ASSET_FOLDER).orEmpty().filter { it.endsWith(".json") }
            for (name in names) {
                if (!storage.exists(name)) {
                    val bytes = assets.open("$ASSET_FOLDER/$name").use { it.readBytes() }
                    storage.write(name, bytes)
                }
            }
            done = true
        } catch (e: IOException) {
            Log.w(TAG, "Could not install sample whiteboards", e)
        }
    }

    private companion object {
        const val ASSET_FOLDER = "samples"
        const val TAG = "SampleBoardInstaller"
    }
}
