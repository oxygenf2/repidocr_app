package io.github.oxygenf2.repidocr_app.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/**
 * Field Notes line icons — 24x24 viewport, 1.7 stroke, round caps/joins.
 * Cached ImageVectors; tint is applied by [Icon].
 */
object FieldIcons {

    private data class Spec(val data: String, val filled: Boolean = false)

    // Circle() is expressed as arc pairs since PathParser accepts path data only.
    private val paths = mapOf(
        "back" to Spec("M20 12H4m6-6l-6 6 6 6"),
        "scan" to Spec("M8 3H3v5m13-5h5v5M3 16v5h5m8 0h5v-5M7 12h10"),
        "camera" to Spec("M8 5l1-2h6l1 2h5v15H3V5z M12 8a4 4 0 1 0 0 8 4 4 0 0 0 0-8"),
        "gallery" to Spec("M6 3h12a3 3 0 0 1 3 3v12a3 3 0 0 1-3 3H6a3 3 0 0 1-3-3V6a3 3 0 0 1 3-3z M9.5 6.5a1.5 1.5 0 1 0 0 3 1.5 1.5 0 0 0 0-3 M3 18l6-6 4 4 4-7 4 9"),
        "batch" to Spec("M7 3h11a3 3 0 0 1 3 3v11a3 3 0 0 1-3 3H7z M3 7v11a3 3 0 0 0 3 3h11 M14 7h6m-6 4h6"),
        "history" to Spec("M3 11a9 9 0 1 1 2 7 M3 5v6h6 m3-4v6l4 2"),
        "settings" to Spec("M3 7h18 M3 17h18 M9 4a3 3 0 1 0 0 6 3 3 0 0 0 0-6 M15 14a3 3 0 1 0 0 6 3 3 0 0 0 0-6"),
        "more" to Spec("M3.8 10.8a1.2 1.2 0 1 0 2.4 0 1.2 1.2 0 1 0 -2.4 0 M10.8 10.8a1.2 1.2 0 1 0 2.4 0 1.2 1.2 0 1 0 -2.4 0 M17.8 10.8a1.2 1.2 0 1 0 2.4 0 1.2 1.2 0 1 0 -2.4 0", filled = true),
        "copy" to Spec("M8 8h11a2 2 0 0 1 2 2v9a2 2 0 0 1-2 2H8a2 2 0 0 1-2-2v-9a2 2 0 0 1 2-2z M16 8V3H3v13h5"),
        "export" to Spec("M12 3v12m-4-4l4 4 4-4 M4 16v5h16v-5"),
        "share" to Spec("M12 3v12 m-4-4l4 4 4-4 M4 16v5h16v-5"),
        "rotate" to Spec("M4 11a8 8 0 1 1 2 7 M4 4v7h7"),
        "flash" to Spec("M13 2L4 14h7l-1 8 10-13h-8z"),
        "check" to Spec("M4 12l6 6L21 6"),
        "close" to Spec("M6 6l12 12M6 18L18 6"),
        "plus" to Spec("M12 4v16M4 12h16"),
        "chevron" to Spec("M9 5l7 7-7 7"),
        "edit" to Spec("M3 21l1-6L17 2l5 5L9 20z M14 5l5 5"),
        "zoom" to Spec("M10 4a6 6 0 1 0 0 12 6 6 0 0 0 0-12 M15 15l6 6 M7 10h6 m-3-3v6"),
        "trash" to Spec("M3 5h18 M8 5V2h8v3 M5 5l1 17h12l1-17 M10 9v9 m4-9v9"),
        "play" to Spec("M8 5l12 7-12 7z", filled = true),
        "pause" to Spec("M8 5v14 M16 5v14"),
        "shield" to Spec("M12 2l8 3v7c0 5-8 10-8 10S4 17 4 12V5z M8 12l3 3 5-6"),
        "search" to Spec("M10 4a6 6 0 1 0 0 12 6 6 0 0 0 0-12 M15 15l6 6"),
        "info" to Spec("M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18 M12 11v6 m0-10v.2"),
    )

    private val cache = mutableMapOf<String, ImageVector>()

    fun get(name: String): ImageVector = cache.getOrPut(name) { build(name) }

    private fun build(name: String): ImageVector {
        val spec = paths.getValue(name)
        val nodes = PathParser().parsePathString(spec.data).toNodes()
        return ImageVector.Builder(
            name = "Field_$name",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            // Compose 1.6+ signature: addPath(pathData, pathFillType, name, fill,
            // fillAlpha, stroke, strokeAlpha, lineWidth, cap, join, miter).
            val strokeBrush = SolidColor(Color.Black)
            if (spec.filled) {
                addPath(
                    nodes,
                    androidx.compose.ui.graphics.PathFillType.NonZero,
                    "p",
                    strokeBrush, 1f,
                    strokeBrush, 1f, 1.2f,
                    StrokeCap.Round, StrokeJoin.Round, 4f,
                )
            } else {
                addPath(
                    nodes,
                    androidx.compose.ui.graphics.PathFillType.NonZero,
                    "p",
                    null, 1f,
                    strokeBrush, 1f, 1.7f,
                    StrokeCap.Round, StrokeJoin.Round, 4f,
                )
            }
        }.build()
    }
}
