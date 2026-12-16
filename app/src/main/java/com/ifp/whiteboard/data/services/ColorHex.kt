package com.ifp.whiteboard.data.services

import java.util.Locale

// ARGB int <-> #RRGGBB / #AARRGGBB
object ColorHex {

    fun format(color: Int): String {
        val alpha = color ushr 24
        return if (alpha == 0xFF) {
            String.format(Locale.US, "#%06X", color and 0xFFFFFF)
        } else {
            String.format(Locale.US, "#%08X", color)
        }
    }

    // anything we can't parse gives back fallback
    fun parse(text: String?, fallback: Int): Int {
        val hex = text?.trim()?.removePrefix("#") ?: return fallback
        if (hex.isEmpty() || !hex.all { it.isHexDigit() }) return fallback
        val value = hex.toLongOrNull(16) ?: return fallback
        return when (hex.length) {
            6 -> (value or 0xFF000000L).toInt()
            8 -> value.toInt()
            else -> fallback
        }
    }

    private fun Char.isHexDigit(): Boolean = this in '0'..'9' || this in 'a'..'f' || this in 'A'..'F'
}
