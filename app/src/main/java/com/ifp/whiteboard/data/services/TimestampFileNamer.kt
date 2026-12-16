package com.ifp.whiteboard.data.services

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// file names like whiteboard_20250131_142530.json
class TimestampFileNamer(private val now: () -> Date = { Date() }) {

    fun newName(extension: String): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(now())
        return "$PREFIX$stamp.$extension"
    }

    companion object {
        const val PREFIX = "whiteboard_"
    }
}
