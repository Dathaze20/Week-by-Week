package io.github.dathaze20.weekbyweek.ui

import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** The app's own line icons, drawn on a 24 by 24 grid. */
enum class Ico(private val path: String) {
    TODAY("M5,5h14a2,2 0,0 1,2 2v11a3,3 0,0 1,-3 3h-12a3,3 0,0 1,-3 -3v-11a2,2 0,0 1,2 -2z M3,10h18 M8,3v4 M16,3v4 M9,15l2,2l4,-4"),
    SHOT("M15,6l3,3l-9,9h-3v-3z M6,18l-3,3 M18,3l3,3 M19.5,4.5l-3,3 M11,10l2,2 M8.5,12.5l2,2"),
    CHART("M4,4v13a3,3 0,0 0,3 3h13 M8,15l4,-5l3,3l5,-7"),
    SETTINGS("M4,7h10 M18,7h2 M14,7a2,2 0,1 0,4 0a2,2 0,1 0,-4 0 M4,17h2 M10,17h10 M6,17a2,2 0,1 0,4 0a2,2 0,1 0,-4 0"),
    PLUS("M12,5v14 M5,12h14"), MINUS("M5,12h14"), BACK("M19,12h-14 M11,6l-6,6l6,6"), CLOSE("M6,6l12,12 M18,6l-12,12"),
    CHECK("M5,13l4,4l10,-10"), NEXT("M9,6l6,6l-6,6"), PREV("M15,6l-6,6l6,6"),
    WATER("M12,3c4,5 6,8 6,11a6,6 0,0 1,-12 0c0,-3 2,-6 6,-11z"),
    CALORIES("M12,3c1,4 6,6 6,11a6,6 0,0 1,-12 0c0,-2 1,-4 3,-5c0,2 1,3 2,3c1,-3 0,-6 1,-9z"),
    FIBER("M5,19c0,-9 5,-14 15,-14c0,10 -5,14 -11,14c-2,0 -4,-1 -4,-3 M4,21c2,-5 5,-8 10,-10"),
    PROTEIN("M12,3c4,0 7,6 7,10.5a7,7 0,0 1,-14 0c0,-4.500 3,-10.5 7,-10.5z M9,13a3,3 0,0 0,3 3"),
    STEPS("M8,4c2,0 3,2 3,5c0,2 -1,4 -3,4s-3,-2 -3,-4c0,-3 1,-5 3,-5z M6,16h4v1a2,2 0,0 1,-4 0z M16,8c2,0 3,2 3,4c0,2 -1,4 -3,4s-3,-2 -3,-4c0,-2 1,-4 3,-4z M14,19h4v0.5a2,2 0,0 1,-4 0z"),
    EXERCISE("M4,9v6 M7,7v10 M17,7v10 M20,9v6 M7,12h10"),
    SCALE("M6,4h12a3,3 0,0 1,3 3v10a3,3 0,0 1,-3 3h-12a3,3 0,0 1,-3 -3v-10a3,3 0,0 1,3 -3z M8,11a4,4 0,0 1,8 0z M12,11l1.500,-2"),
    FACE("M3,12a9,9 0,1 0,18 0a9,9 0,1 0,-18 0 M8,14.5c1,1.500 2.500,2 4,2s3,-0.5 4,-2 M9,9.5v0.5 M15,9.5v0.5"),
    BODY("M9.5,5a2.500,2.500 0,1 0,5 0a2.500,2.500 0,1 0,-5 0 M7,21v-7l-2,-4c0,-1.500 1,-2 2,-2h10c1,0 2,0.5 2,2l-2,4v7 M12,15v6"),
    RULER("M4,16l12,-12l4,4l-12,12z M8,12l2,2 M11,9l2,2 M14,6l2,2"),
    CAMERA("M4,8h3l2,-3h6l2,3h3a1,1 0,0 1,1 1v9a2,2 0,0 1,-2 2h-14a2,2 0,0 1,-2 -2v-9a1,1 0,0 1,1 -1z M8.5,13.5a3.500,3.500 0,1 0,7 0a3.500,3.500 0,1 0,-7 0"),
    BELL("M6,16v-5a6,6 0,0 1,12 0v5l2,2h-16z M10,21h4"),
    LOCK("M7,11h10a2,2 0,0 1,2 2v6a2,2 0,0 1,-2 2h-10a2,2 0,0 1,-2 -2v-6a2,2 0,0 1,2 -2z M8,11v-3a4,4 0,0 1,8 0v3"),
    HEART("M12,20c-5,-3.500 -9,-7 -9,-11a4.500,4.500 0,0 1,9 -2a4.500,4.500 0,0 1,9 2c0,4 -4,7.5 -9,11z"),
    DOWN("M12,4v12 M7,11l5,5l5,-5 M5,20h14"), SAVE("M12,16v-12 M7,9l5,-5l5,5 M5,14v4a2,2 0,0 0,2 2h10a2,2 0,0 0,2 -2v-4"),
    SHIELD("M12,3l8,3v6c0,4.500 -3.500,7.5 -8,9c-4.500,-1.500 -8,-4.500 -8,-9v-6z M9,12l2,2l4,-4"),
    HELP("M3,12a9,9 0,1 0,18 0a9,9 0,1 0,-18 0 M9.5,9.5a2.500,2.500 0,1 1,3.500 2.300c-0.7,0.4 -1,0.9 -1,1.700 M12,16.8v0.2"),
    INFO("M3,12a9,9 0,1 0,18 0a9,9 0,1 0,-18 0 M12,11v6 M12,7.500v0.2"),
    WARN("M12,4l9,16h-18z M12,10v4.500 M12,17v0.2"),
    EDIT("M5,19l1,-4l10,-10l3,3l-10,10z M14,7l3,3"), TRASH("M5,7h14 M10,4h4 M7,7l1,13h8l1,-13 M10,11v5 M14,11v5"),
    BOX("M4,8l8,-4l8,4v9l-8,4l-8,-4z M4,8l8,4l8,-4 M12,12v9"), CLOCK("M3,12a9,9 0,1 0,18 0a9,9 0,1 0,-18 0 M12,7v5l3,2"),
    SHARE("M12,3v12 M8,7l4,-4l4,4 M6,12h-1v8h14v-8h-1"), PERSON("M8,8a4,4 0,1 0,8 0a4,4 0,1 0,-8 0 M4,21c0,-4 3.500,-6 8,-6s8,2 8,6"),
    TARGET("M3,12a9,9 0,1 0,18 0a9,9 0,1 0,-18 0 M8,12a4,4 0,1 0,8 0a4,4 0,1 0,-8 0"), PAUSE("M8,5v14 M16,5v14"),
    DROP("M12,4c3.500,4.500 5,7 5,9.500a5,5 0,0 1,-10 0c0,-2.500 1.500,-5 5,-9.500z M10,14h4 M12,12v4"), GRID("M4,4h6v6h-6z M14,4h6v6h-6z M4,14h6v6h-6z M14,14h6v6h-6z"),
    SUN("M8,12a4,4 0,1 0,8 0a4,4 0,1 0,-8 0 M12,2v2 M12,20v2 M2,12h2 M20,12h2 M5,5l1.500,1.500 M17.5,17.5l1.500,1.500 M5,19l1.500,-1.500 M17.5,6.500l1.500,-1.500"),
    BOLT("M13,3l-7,11h6l-1,7l7,-11h-6z"), LINK("M14,4h6v6 M20,4l-9,9 M18,14v5h-13v-13h5"), UNDO("M9,7l-5,5l5,5 M4,12h11a5,5 0,0 1,0 8h-3");

    val vector: ImageVector by lazy {
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).addPath(
            PathParser().parsePathString(path).toNodes(), stroke = SolidColor(Color.Black), strokeLineWidth = 1.9f,
            strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
        ).build()
    }
}

/** [says] is read aloud by TalkBack. Leave it null when text next to the icon already says it. */
@Composable
fun Pic(icon: Ico, says: String? = null, tint: Color = look.ink, size: Dp = 24.dp, modifier: Modifier = Modifier) =
    Icon(icon.vector, says, modifier.size(size), tint)
