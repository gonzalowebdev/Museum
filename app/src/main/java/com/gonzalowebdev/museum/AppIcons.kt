package com.gonzalowebdev.museum

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** Íconos propios en SVG (cuadrícula de 24, trazo de 2). Se tiñen con el color del Icon. */
object AppIcons {
    private fun stroke(name: String, vararg d: String, w: Float = 2f): ImageVector {
        val b = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
        for (p in d) b.addPath(
            pathData = addPathNodes(p), fill = null, stroke = SolidColor(Color.Black), strokeLineWidth = w,
            strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round
        )
        return b.build()
    }

    private fun fill(name: String, vararg d: String): ImageVector {
        val b = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
        for (p in d) b.addPath(pathData = addPathNodes(p), fill = SolidColor(Color.Black))
        return b.build()
    }

    val Menu = stroke("menu", "M4 6h16", "M4 12h16", "M4 18h16")
    val Close = stroke("close", "M6 6l12 12", "M18 6L6 18")
    val Search = stroke("search", "M17 11a6 6 0 1 1-12 0a6 6 0 0 1 12 0z", "M21 21l-5.2-5.2")
    val Add = stroke("add", "M12 5v14", "M5 12h14")
    val Back = stroke("back", "M19 12H5", "M11 6l-6 6l6 6")
    val Forward = stroke("forward", "M5 12h14", "M13 6l6 6l-6 6")
    val Check = stroke("check", "M5 13l4 4L19 7")
    val External = stroke("external", "M7 17L17 7", "M8 7h9v9")
    val Share = stroke(
        "share", "M21 5a3 3 0 1 1-6 0a3 3 0 0 1 6 0z", "M9 12a3 3 0 1 1-6 0a3 3 0 0 1 6 0z",
        "M21 19a3 3 0 1 1-6 0a3 3 0 0 1 6 0z", "M8.6 10.5l6.8-4", "M8.6 13.5l6.8 4"
    )
    val Refresh = stroke("refresh", "M4 12a8 8 0 0 1 14-5.3L20 9", "M20 4v5h-5", "M20 12a8 8 0 0 1-14 5.3L4 15", "M4 20v-5h5")
    val Trash = stroke("trash", "M4 7h16", "M10 11v6", "M14 11v6", "M6 7l1 12a2 2 0 0 0 2 2h6a2 2 0 0 0 2-2l1-12", "M9 7V4h6v3")
    val Edit = stroke("edit", "M4 20l1-5L16 4a2.1 2.1 0 0 1 3 3L8 18z", "M14 6l3 3")
    val Settings = stroke(
        "settings", "M4 8h9", "M17 8h3", "M4 16h3", "M11 16h9",
        "M17 8a2 2 0 1 1-4 0a2 2 0 0 1 4 0z", "M11 16a2 2 0 1 1-4 0a2 2 0 0 1 4 0z"
    )
    val Note = stroke("note", "M6 3h8l5 5v11a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2z", "M14 3v5h5", "M8 13h8", "M8 17h5")
    val Cassette = stroke(
        "cassette", "M4 6h16a1 1 0 0 1 1 1v10a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1V7a1 1 0 0 1 1-1z",
        "M10.5 12.5a2 2 0 1 1-4 0a2 2 0 0 1 4 0z", "M17.5 12.5a2 2 0 1 1-4 0a2 2 0 0 1 4 0z", "M9 18l1.5-2.5h3L15 18"
    )
    val Dice = stroke(
        "dice", "M5 3h14a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2z",
        "M8 8h.01", "M16 8h.01", "M12 12h.01", "M8 16h.01", "M16 16h.01", w = 2.2f
    )
    val Target = stroke("target", "M21 12a9 9 0 1 1-18 0a9 9 0 0 1 18 0z", "M16 12a4 4 0 1 1-8 0a4 4 0 0 1 8 0z", "M12 12h.01", w = 2.2f)
    val ImageIcon = stroke(
        "image", "M5 4h14a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2z",
        "M9.5 9.5h.01", "M21 16l-5-5L6 20"
    )
    val Video = stroke(
        "video", "M4 6h10a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2z", "M16 10l6-3v10l-6-3"
    )
    val Play = fill("play", "M7 4.5v15a1 1 0 0 0 1.5.9l12-7.5a1 1 0 0 0 0-1.8l-12-7.5A1 1 0 0 0 7 4.5z")
    val Pause = fill("pause", "M7 4h3.5v16H7z", "M13.5 4H17v16h-3.5z")
    val Stop = fill("stop", "M6 6h12v12H6z")
    val Rec = fill("rec", "M12 4a8 8 0 1 0 0 16a8 8 0 1 0 0-16z")
    val Shuffle = stroke("shuffle", "M3 7h4l10 10h4", "M3 17h4l3-3", "M14 10l3-3h4", "M18 4l3 3l-3 3", "M18 14l3 3l-3 3")
    val List = stroke("list", "M9 6h11", "M9 12h11", "M9 18h11", "M4 6h.01", "M4 12h.01", "M4 18h.01", w = 2.2f)
    val Link = stroke(
        "link", "M10 14a4 4 0 0 0 5.7 0l3-3a4 4 0 0 0-5.7-5.7l-1 1", "M14 10a4 4 0 0 0-5.7 0l-3 3a4 4 0 0 0 5.7 5.7l1-1"
    )

    // marcas de sitios (blanco sobre fondo de color)
    val MarkYoutube = fill("yt", "M10 8l6 4l-6 4z")
    val MarkTikTok = stroke("tt", "M14 4v10.5a3.5 3.5 0 1 1-3.5-3.5", "M14 4c.4 2.4 2 3.9 4.5 4.2")
    val MarkX = stroke("x", "M6 6l12 12", "M18 6L6 18", w = 2.4f)
    val MarkFacebook = fill("fb", "M13.5 20v-7h2.4l.4-3h-2.8V8.3c0-.8.3-1.3 1.4-1.3h1.5V4.3C15.7 4.2 14.9 4 14 4c-2.2 0-3.7 1.3-3.7 3.7V10H8v3h2.3v7z")
    val MarkReddit = stroke(
        "rd", "M19 13.5c0 3-3.1 5-7 5s-7-2-7-5s3.1-4.5 7-4.5s7 1.5 7 4.5z", "M12 9l1-4l3.5 1", "M9.5 13h.01", "M14.5 13h.01", "M9.5 16c1.5 1 3.5 1 5 0",
        w = 1.8f
    )
    val MarkSpotify = stroke("sp", "M6.5 10c3.5-1.2 7.5-1 11 1", "M7 13.3c3-.9 6-.6 9 1", "M7.6 16.4c2.5-.6 5-.4 7.2.8", w = 2.2f)
    val MarkPinterest = stroke("pin", "M10 20l1.8-7.5", "M11.8 12.5c3 .6 5.2-1.3 5.2-4a5 5 0 0 0-10 .7c0 1.4.6 2.5 1.6 3", w = 2f)
}
