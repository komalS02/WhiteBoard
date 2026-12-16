package com.ifp.whiteboard.domain.models

// jsonName is what goes in the "type" field
enum class ShapeType(val jsonName: String) {
    RECTANGLE("rectangle"),
    CIRCLE("circle"),
    LINE("line"),
    POLYGON("polygon");

    companion object {
        fun fromJsonName(name: String): ShapeType? =
            entries.firstOrNull { it.jsonName.equals(name.trim(), ignoreCase = true) }
    }
}
