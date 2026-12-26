package org.verse.app.ui

import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** Hairline icons drawn for this app (24 dp grid, 1.7 dp stroke) to sit with SF-style UI text. */
object VerseIcons {
    private fun stroke(name: String, vararg paths: String, width: Float = 1.7f) =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            for (d in paths) {
                addPath(
                    addPathNodes(d), stroke = SolidColor(androidx.compose.ui.graphics.Color.Black),
                    strokeLineWidth = width, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
                )
            }
        }.build()

    private fun filled(name: String, vararg paths: String) =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            for (d in paths) addPath(addPathNodes(d), fill = SolidColor(androidx.compose.ui.graphics.Color.Black))
        }.build()

    private const val HEART =
        "M12 19.6s-7.5-4.5-7.5-10A4.2 4.2 0 0 1 12 7.1a4.2 4.2 0 0 1 7.5 2.5c0 5.5-7.5 10-7.5 10Z"

    val Today by lazy {
        stroke(
            "today", "M16 12a4 4 0 1 1-8 0a4 4 0 1 1 8 0Z", "M12 3v2", "M12 19v2", "M3 12h2", "M19 12h2",
            "M5.6 5.6l1.4 1.4", "M17 17l1.4 1.4", "M5.6 18.4l1.4-1.4", "M17 7l1.4-1.4",
        )
    }
    val Library by lazy {
        stroke("library", "M4 4.5h3.5v15H4Z", "M9.5 4.5H13v15H9.5Z", "M15.2 5.6l3.2-0.9l3.6 13.6l-3.2 0.9Z")
    }
    val Collections by lazy { stroke("collections", "M7 3.5h10a1 1 0 0 1 1 1V20l-6-3.8L6 20V4.5a1 1 0 0 1 1-1Z") }
    val Profile by lazy {
        stroke("profile", "M15.5 8.5a3.5 3.5 0 1 1-7 0a3.5 3.5 0 1 1 7 0Z", "M5 20c0.8-3.6 3.6-5.5 7-5.5s6.2 1.9 7 5.5")
    }
    val Search by lazy { stroke("search", "M17 10.5a6.5 6.5 0 1 1-13 0a6.5 6.5 0 1 1 13 0Z", "M15.3 15.3L20 20", width = 2f) }
    val Back by lazy { stroke("back", "M15 5l-7 7l7 7", width = 2.1f) }
    val Chevron by lazy { stroke("chevron", "M9.5 6l6 6l-6 6", width = 1.9f) }
    val Close by lazy { stroke("close", "M7 7l10 10", "M17 7L7 17", width = 2f) }
    val Plus by lazy { stroke("plus", "M12 5v14", "M5 12h14", width = 2f) }
    val Check by lazy { stroke("check", "M5 12.5l4.5 4.5L19 7.5", width = 2.1f) }
    val Heart by lazy { stroke("heart", HEART) }
    val HeartFilled by lazy { filled("heart-filled", HEART) }
    val Shuffle by lazy {
        stroke(
            "shuffle", "M4 7h3.5c2 0 3.2 1 4.3 2.6l2.4 3.8c1.1 1.6 2.3 2.6 4.3 2.6H20",
            "M4 17h3.5c1.5 0 2.5-0.6 3.4-1.6", "M13.1 8.6c0.9-1 1.9-1.6 3.4-1.6H20",
            "M17.5 4.5L20 7l-2.5 2.5", "M17.5 14.5L20 17l-2.5 2.5",
        )
    }
    val Undo by lazy { stroke("undo", "M9 14L4.5 9.5L9 5", "M4.5 9.5H14a5.5 5.5 0 0 1 0 11h-3") }
    val Translate by lazy {
        stroke(
            "translate", "M4 5h8", "M8 3.5V5", "M10.5 5c-0.8 3.6-3 6.5-6 8", "M6.2 8.3c1 1.8 2.6 3.4 4.6 4.4",
            "M12.5 20l3.5-9l3.5 9", "M13.7 17h4.6",
        )
    }
    val LineGuide by lazy { stroke("line-guide", "M5 5.5h14", "M5 18.5h14", "M3.5 10h17v4h-17Z") }
    val TextSize by lazy {
        stroke("text-size", "M3 18l4-11l4 11", "M4.4 14.5h5.2", "M13 18l3.2-8.5l3.3 8.5", "M14.1 15.3h4.3")
    }
    val Trash by lazy {
        stroke(
            "trash", "M5 7h14", "M10 7V5h4v2", "M7 7l0.8 12.2a1 1 0 0 0 1 0.8h6.4a1 1 0 0 0 1-0.8L17 7",
            "M10.5 10.5v6", "M13.5 10.5v6",
        )
    }
    val Sparkle by lazy { stroke("sparkle", "M12 3.5l1.9 5.1l5.1 1.9l-5.1 1.9L12 17.5l-1.9-5.1L5 10.5l5.1-1.9Z") }
    val Pack by lazy { stroke("pack", "M12 3l8 4.5v9L12 21l-8-4.5v-9Z", "M4 7.5l8 4.5l8-4.5", "M12 12v9") }
    val Globe by lazy {
        stroke(
            "globe", "M20.5 12a8.5 8.5 0 1 1-17 0a8.5 8.5 0 1 1 17 0Z", "M3.5 12h17",
            "M12 3.5c2.4 2.3 3.6 5.1 3.6 8.5s-1.2 6.2-3.6 8.5c-2.4-2.3-3.6-5.1-3.6-8.5S9.6 5.8 12 3.5Z",
        )
    }
    val Moon by lazy { stroke("moon", "M19.5 14.5A8 8 0 0 1 9.5 4.5a8 8 0 1 0 10 10Z") }
    val Info by lazy { stroke("info", "M20.5 12a8.5 8.5 0 1 1-17 0a8.5 8.5 0 1 1 17 0Z", "M12 11v5.5", "M12 7.6v0.2", width = 1.8f) }
    val Import by lazy {
        stroke("import", "M12 4v11", "M7.5 10.5L12 15l4.5-4.5", "M4.5 15.5v3A1.5 1.5 0 0 0 6 20h12a1.5 1.5 0 0 0 1.5-1.5v-3")
    }
    val Contrast by lazy {
        stroke("contrast", "M20.5 12a8.5 8.5 0 1 1-17 0a8.5 8.5 0 1 1 17 0Z", "M12 3.5v17", "M12 7h4.5", "M12 11h7", "M12 15h6.5")
    }
    val Lock by lazy { stroke("lock", "M6 11h12v9H6Z", "M8.5 11V8a3.5 3.5 0 0 1 7 0v3") }
    val Share by lazy {
        stroke("share", "M12 15V4", "M8 8l4-4l4 4", "M5 12v6.5A1.5 1.5 0 0 0 6.5 20h11a1.5 1.5 0 0 0 1.5-1.5V12")
    }
    val Quote by lazy {
        stroke(
            "quote",
            "M10 11H6.5A1.5 1.5 0 0 1 5 9.5V8a3 3 0 0 1 3-3h1v6l-1.5 5",
            "M19 11h-3.5A1.5 1.5 0 0 1 14 9.5V8a3 3 0 0 1 3-3h1v6l-1.5 5",
        )
    }
    val BookmarkPlus by lazy {
        stroke(
            "bookmark-plus",
            "M6.5 4h11a1 1 0 0 1 1 1v15l-6.5-4.2L5.5 20V5a1 1 0 0 1 1-1Z",
            "M12 7.5v5",
            "M9.5 10h5",
        )
    }
    val Download by lazy {
        stroke("download", "M12 4v11", "M8 11l4 4l4-4", "M5 19h14")
    }
    val Edit by lazy {
        stroke("edit", "M4 20h4l10.5-10.5a2 2 0 0 0-2.8-2.8L5.2 17.2L4 20Z", "M13.5 6.5l4 4")
    }
    val ArrowUp by lazy { stroke("arrow-up", "M12 18V6", "M7 11l5-5l5 5") }
    val ArrowDown by lazy { stroke("arrow-down", "M12 6v12", "M7 13l5 5l5-5") }
    val Cloud by lazy {
        stroke(
            "cloud",
            "M7.5 18h9.5a3.5 3.5 0 0 0 .4-7A5 5 0 0 0 7.8 9.2A3.8 3.8 0 0 0 7.5 18Z",
        )
    }
    val Key by lazy {
        stroke(
            "key",
            "M11 11a4 4 0 1 1-8 0a4 4 0 1 1 8 0Z",
            "M11 11h10",
            "M17 11v3",
            "M20 11v2.5",
        )
    }
    val Write by lazy {
        stroke(
            "write",
            "M5 4.5h9l4 4V19a1.5 1.5 0 0 1-1.5 1.5h-11A1.5 1.5 0 0 1 4 19V6a1.5 1.5 0 0 1 1-1.5Z",
            "M8 12h8",
            "M8 15.5h5.5",
        )
    }
}
