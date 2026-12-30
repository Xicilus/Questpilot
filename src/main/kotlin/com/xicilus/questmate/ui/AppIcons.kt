package com.xicilus.questmate.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/**
 * Small, consistent line-icon set (24px grid, rounded caps) drawn locally so the app keeps its
 * modern look without pulling in the very large material-icons-extended artifact.
 */
object AppIcons {
    val Dashboard: ImageVector by lazy {
        strokeIcon("Dashboard", "M4 3h5v8H4z", "M15 3h5v5h-5z", "M15 12h5v9h-5z", "M4 15h5v6H4z")
    }
    val Users: ImageVector by lazy {
        filledIcon(
            "Users",
            "M9 11.5a4 4 0 1 0 0-8 4 4 0 0 0 0 8z",
            "M2 19.5c0-3.6 3.1-6 7-6s7 2.4 7 6c0 .8-.6 1.5-1.5 1.5h-11C2.6 21 2 20.3 2 19.5z",
            "M16.5 11.5a3.25 3.25 0 1 0 0-6.5 3.25 3.25 0 0 0 0 6.5z",
            "M17.5 21h3c.8 0 1.5-.6 1.5-1.4 0-3-2.2-5.4-5.2-5.9 1.3 1.3 2.2 3.2 2.2 5.3 0 .8-.2 1.4-.5 2z"
        )
    }
    val Activity: ImageVector by lazy {
        strokeIcon("Activity", "M22 12h-4l-3 8.5L9 3.5 6 12H2")
    }
    val Settings: ImageVector by lazy {
        strokeIcon(
            "Settings",
            "M12.22 2h-.44a2 2 0 0 0-2 2v.18a2 2 0 0 1-1 1.73l-.43.25a2 2 0 0 1-2 0l-.15-.08a2 2 0 0 0-2.73.73l-.22.38a2 2 0 0 0 .73 2.73l.15.1a2 2 0 0 1 1 1.72v.51a2 2 0 0 1-1 1.74l-.15.09a2 2 0 0 0-.73 2.73l.22.38a2 2 0 0 0 2.73.73l.15-.08a2 2 0 0 1 2 0l.43.25a2 2 0 0 1 1 1.73V20a2 2 0 0 0 2 2h.44a2 2 0 0 0 2-2v-.18a2 2 0 0 1 1-1.73l.43-.25a2 2 0 0 1 2 0l.15.08a2 2 0 0 0 2.73-.73l.22-.39a2 2 0 0 0-.73-2.73l-.15-.08a2 2 0 0 1-1-1.74v-.5a2 2 0 0 1 1-1.74l.15-.09a2 2 0 0 0 .73-2.73l-.22-.38a2 2 0 0 0-2.73-.73l-.15.08a2 2 0 0 1-2 0l-.43-.25a2 2 0 0 1-1-1.73V4a2 2 0 0 0-2-2z",
            "M15 12a3 3 0 1 1-6 0 3 3 0 0 1 6 0z"
        )
    }
    val Info: ImageVector by lazy {
        strokeIcon("Info", "M22 12a10 10 0 1 1-20 0 10 10 0 0 1 20 0z", "M12 16v-4", "M12 8h.01")
    }
    val Refresh: ImageVector by lazy {
        strokeIcon(
            "Refresh",
            "M3 12a9 9 0 0 1 9-9 9.75 9.75 0 0 1 6.74 2.74L21 8",
            "M21 3v5h-5",
            "M21 12a9 9 0 0 1-9 9 9.75 9.75 0 0 1-6.74-2.74L3 16",
            "M8 16H3v5"
        )
    }
    val Moon: ImageVector by lazy {
        strokeIcon("Moon", "M12 3a6 6 0 0 0 9 9 9 9 0 1 1-9-9z")
    }
    val Sun: ImageVector by lazy {
        strokeIcon(
            "Sun",
            "M16 12a4 4 0 1 1-8 0 4 4 0 0 1 8 0z",
            "M12 2v2", "M12 20v2", "M4.93 4.93l1.41 1.41", "M17.66 17.66l1.41 1.41",
            "M2 12h2", "M20 12h2", "M6.34 17.66l-1.41 1.41", "M19.07 4.93l-1.41 1.41"
        )
    }
    val Monitor: ImageVector by lazy {
        strokeIcon(
            "Monitor",
            "M3 4h18a1 1 0 0 1 1 1v11a1 1 0 0 1-1 1H3a1 1 0 0 1-1-1V5a1 1 0 0 1 1-1z",
            "M8 21h8", "M12 17v4"
        )
    }
    val Play: ImageVector by lazy {
        filledIcon("Play", "M7 4.5v15a.6.6 0 0 0 .92.5l11.5-7.5a.6.6 0 0 0 0-1L7.92 4a.6.6 0 0 0-.92.5z")
    }
    val Stop: ImageVector by lazy {
        filledIcon("Stop", "M6 5h12a1 1 0 0 1 1 1v12a1 1 0 0 1-1 1H6a1 1 0 0 1-1-1V6a1 1 0 0 1 1-1z")
    }
    val Check: ImageVector by lazy {
        strokeIcon("Check", "M20 6 9 17l-5-5", width = 2.2f)
    }
    val CheckCircle: ImageVector by lazy {
        strokeIcon("CheckCircle", "M22 12a10 10 0 1 1-20 0 10 10 0 0 1 20 0z", "m9 12 2 2 4-4")
    }
    val Clock: ImageVector by lazy {
        // A stopwatch; the hand is cut out of the face.
        filledIcon(
            "Clock",
            "M9.5 1.5h5a1 1 0 0 1 0 2h-5a1 1 0 0 1 0-2z",
            "M12 5a8.5 8.5 0 1 0 0 17 8.5 8.5 0 0 0 0-17z M11 8.5h2v5.6h-2z",
            evenOdd = true
        )
    }
    val Orb: ImageVector by lazy {
        // A sphere with a four-point sparkle cut out of it.
        filledIcon(
            "Orb",
            "M12 2a10 10 0 1 0 0 20 10 10 0 0 0 0-20z M12 5.5l1.8 4.7 4.7 1.8-4.7 1.8-1.8 4.7-1.8-4.7-4.7-1.8 4.7-1.8z",
            evenOdd = true
        )
    }
    val Quest: ImageVector by lazy {
        // A compass.
        filledIcon(
            "Quest",
            "M12 2a10 10 0 1 0 0 20 10 10 0 0 0 0-20z M17 7l-3 7-7 3 3-7z M12 10.7a1.3 1.3 0 1 0 0 2.6 1.3 1.3 0 0 0 0-2.6z",
            evenOdd = true
        )
    }
    val Bolt: ImageVector by lazy {
        filledIcon("Bolt", "M13 2 3 14h9l-1 8 10-12h-9l1-8z")
    }
    val Rocket: ImageVector by lazy {
        strokeIcon(
            "Rocket",
            "M4.5 16.5c-1.5 1.26-2 5-2 5s3.74-.5 5-2c.71-.84.7-2.13-.09-2.91a2.18 2.18 0 0 0-2.91-.09z",
            "M12 15l-3-3a22 22 0 0 1 2-3.95A12.88 12.88 0 0 1 22 2c0 2.72-.78 7.5-6 11a22.35 22.35 0 0 1-4 2z",
            "M9 12H4s.55-3.03 2-4c1.62-1.08 5 0 5 0",
            "M12 15v5s3.03-.55 4-2c1.08-1.62 0-5 0-5"
        )
    }
    val ArrowRight: ImageVector by lazy {
        strokeIcon("ArrowRight", "M5 12h14", "m12 5 7 7-7 7", width = 2.1f)
    }
    val ChevronRight: ImageVector by lazy {
        strokeIcon("ChevronRight", "m9 18 6-6-6-6", width = 2.1f)
    }
    val ChevronDown: ImageVector by lazy {
        strokeIcon("ChevronDown", "m6 9 6 6 6-6", width = 2.1f)
    }
    val Lock: ImageVector by lazy {
        strokeIcon("Lock", "M5 11h14v10H5z", "M8 11V7a4 4 0 0 1 8 0v4", "M12 15v2")
    }
    val More: ImageVector by lazy {
        strokeIcon("More", "M12 5h.01", "M12 12h.01", "M12 19h.01", width = 2.8f)
    }
    val X: ImageVector by lazy {
        strokeIcon("X", "M18 6 6 18", "M6 6l12 12", width = 2.1f)
    }
    val ExternalLink: ImageVector by lazy {
        strokeIcon("ExternalLink", "M15 3h6v6", "M10 14 21 3", "M18 13v6a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2h6")
    }
    val Trash: ImageVector by lazy {
        strokeIcon("Trash", "M3 6h18", "M19 6v14a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V6", "M8 6V4a2 2 0 0 1 2-2h4a2 2 0 0 1 2 2v2", "M10 11v6", "M14 11v6")
    }
    val Alert: ImageVector by lazy {
        strokeIcon("Alert", "m21.73 18-8-14a2 2 0 0 0-3.48 0l-8 14A2 2 0 0 0 4 21h16a2 2 0 0 0 1.73-3z", "M12 9v4", "M12 17h.01")
    }
    val Copy: ImageVector by lazy {
        strokeIcon(
            "Copy",
            "M10 8h10a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2H10a2 2 0 0 1-2-2V10a2 2 0 0 1 2-2z",
            "M4 16a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2h10a2 2 0 0 1 2 2"
        )
    }
    val Terminal: ImageVector by lazy {
        strokeIcon("Terminal", "m4 17 6-6-6-6", "M12 19h8")
    }
    val Code: ImageVector by lazy {
        strokeIcon("Code", "m18 16 4-4-4-4", "m6 8-4 4 4 4", "m14.5 4-5 16")
    }
    val Shield: ImageVector by lazy {
        strokeIcon(
            "Shield",
            "M20 13c0 5-3.5 7.5-7.66 8.95a1 1 0 0 1-.67-.01C7.5 20.5 4 18 4 13V6a1 1 0 0 1 1-1c2 0 4.5-1.2 6.24-2.72a1.17 1.17 0 0 1 1.52 0C14.51 3.81 17 5 19 5a1 1 0 0 1 1 1z",
            "m9 12 2 2 4-4"
        )
    }
    val Plus: ImageVector by lazy {
        strokeIcon("Plus", "M12 5v14", "M5 12h14", width = 2.1f)
    }
    val BarChart: ImageVector by lazy {
        strokeIcon("BarChart", "M3 3v18h18", "M18 17V9", "M13 17V5", "M8 17v-3")
    }
    val Calendar: ImageVector by lazy {
        strokeIcon("Calendar", "M5 4h14a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2z", "M16 2v4", "M8 2v4", "M3 10h18")
    }
    val Download: ImageVector by lazy {
        strokeIcon("Download", "M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4", "m7 10 5 5 5-5", "M12 15V3")
    }
    val Message: ImageVector by lazy {
        strokeIcon("Message", "M21 15a2 2 0 0 1-2 2H7l-4 4V5a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2z")
    }
    val Sparkles: ImageVector by lazy {
        strokeIcon(
            "Sparkles",
            "M12 3l1.9 5.1L19 10l-5.1 1.9L12 17l-1.9-5.1L5 10l5.1-1.9z",
            "M19 3v4", "M17 5h4"
        )
    }
    val Power: ImageVector by lazy {
        strokeIcon("Power", "M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4", "m16 17 5-5-5-5", "M21 12H9")
    }
    val Bell: ImageVector by lazy {
        strokeIcon("Bell", "M18 8A6 6 0 0 0 6 8c0 7-3 9-3 9h18s-3-2-3-9", "M13.73 21a2 2 0 0 1-3.46 0")
    }

    /** Gradient four-point star used for the QuestPilot brand mark. */
    val QuestStar: ImageVector by lazy {
        ImageVector.Builder(
            name = "QuestStar",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            addPath(
                pathData = PathParser().parsePathString(
                    "M12 1.8C12.8 7.4 16.6 11.2 22.2 12 16.6 12.8 12.8 16.6 12 22.2 11.2 16.6 7.4 12.8 1.8 12 7.4 11.2 11.2 7.4 12 1.8Z"
                ).toNodes(),
                fill = Brush.linearGradient(
                    listOf(Color(0xFFFFFFFF), Color(0xFFC4B5FD)),
                    start = Offset(2f, 2f),
                    end = Offset(22f, 22f)
                )
            )
        }.build()
    }
}

private fun strokeIcon(name: String, vararg paths: String, width: Float = 1.9f): ImageVector {
    val builder = ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    )
    for (path in paths) {
        builder.addPath(
            pathData = PathParser().parsePathString(path).toNodes(),
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = width,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        )
    }
    return builder.build()
}

private fun filledIcon(name: String, vararg paths: String, evenOdd: Boolean = false): ImageVector {
    val builder = ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    )
    for (path in paths) {
        builder.addPath(
            pathData = PathParser().parsePathString(path).toNodes(),
            fill = SolidColor(Color.Black),
            pathFillType = if (evenOdd) androidx.compose.ui.graphics.PathFillType.EvenOdd else androidx.compose.ui.graphics.PathFillType.NonZero
        )
    }
    return builder.build()
}
