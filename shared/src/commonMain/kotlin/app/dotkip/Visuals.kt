package app.dotkip

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import app.dotkip.resources.*
import org.jetbrains.compose.resources.stringResource

internal val sea = Color(0xff006e60)
internal val light = lightColorScheme(
    primary = sea, onPrimary = Color.White, primaryContainer = Color(0xffd8f4ea),
    onPrimaryContainer = Color(0xff005448), surface = Color.White, background = Color(0xfff6f8f7),
    onSurface = Color(0xff142724), onBackground = Color(0xff142724),
    onSurfaceVariant = Color(0xff536460), outlineVariant = Color(0xffd6e0dc),
    surfaceVariant = Color(0xffe7eeeb), outline = Color(0xff677c76)
)
internal val dark = darkColorScheme(
    primary = Color(0xff7be2c7), onPrimary = Color(0xff00382e),
    primaryContainer = Color(0xff114d41), onPrimaryContainer = Color(0xffa0f2df),
    surface = Color(0xff192522), background = Color(0xff101816), onSurface = Color(0xffedf5f1),
    onBackground = Color(0xffedf5f1), onSurfaceVariant = Color(0xffb9ccc5),
    outlineVariant = Color(0xff3d4d49), surfaceVariant = Color(0xff263733)
)

internal enum class Glyph(val path: String) {
    Text("M4 7V4H20V7 M12 4V20 M8 20H16"),
    Link("M10 13Q13 17 17 13L20 10Q24 6 20 3Q17 0 13 4L11 6 M14 11Q11 7 7 11L4 14Q0 18 4 21Q7 24 11 20L13 18"),
    Wifi("M2 8Q12 -1 22 8 M5 12Q12 5 19 12 M8.5 16Q12 12.5 15.5 16 M12 20L12 19.7"),
    Save("M12 3V15 M7 10L12 15L17 10 M4 15V20H20V15"),
    Share("M12 15V2 M7 7L12 2L17 7 M6 10H4V21H20V10H18"),
    Photo("M3 4H21V20H3Z M3 16L8 11L13 16L16 13L21 18 M15 8V8.3"),
    Copy("M8 8H20V21H8Z M15 5V3H4V16H5"),
    Bolt("M14 2L4 14H11L10 22L20 10H13Z"),
    Eye("M2 12Q12 -3 22 12Q12 27 2 12Z M9 12A3 3 0 1 0 15 12A3 3 0 1 0 9 12"),
    Hide("M2 12Q12 -3 22 12Q12 27 2 12Z M3 3L21 21"),
    Scan("M3 8V3H8 M16 3H21V8 M21 16V21H16 M8 21H3V16 M5 12H19"),
    Plus("M5 12H19 M12 5V19"),
    External("M13 4H20V11 M20 4L10 14 M9 5H4V20H19V15")
}

@Composable
internal fun Symbol(glyph: Glyph, label: String? = null, tint: Color = LocalContentColor.current) {
    val path = remember(glyph) { PathParser().parsePathString(glyph.path).toPath() }
    Canvas(Modifier.size(20.dp).semantics { if (label != null) contentDescription = label }) {
        scale(size.width / 24, pivot = Offset.Zero) {
            drawPath(path, tint, style = Stroke(2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

@Composable
internal fun Mark(modifier: Modifier) {
    Canvas(modifier) {
        scale(size.width / 40, pivot = Offset.Zero) {
            drawRoundRect(sea, size = Size(40f, 40f), cornerRadius = CornerRadius(12f))
            for ((x,y) in listOf(8f to 8f, 22f to 8f, 8f to 22f)) {
                drawRoundRect(Color.White, Offset(x, y), Size(10f, 10f), CornerRadius(3f))
            }
            drawCircle(Color(0xff96f3c4), 5f, Offset(27f, 27f))
        }
    }
}

@Composable
internal fun CodeImage(matrix: Matrix, modifier: Modifier) {
    val description = stringResource(Res.string.preview)
    Canvas(modifier.semantics { contentDescription = description }) {
        val scale = (size.minDimension / matrix.side).toInt()
        val start = ((size.minDimension - scale * matrix.side) / 2).toInt()
        drawRect(Color.White)
        val square = Size(scale.toFloat(), scale.toFloat())
        for (y in 0 until matrix.side) for (x in 0 until matrix.side) {
            if (matrix.black(x,y)) drawRect(Color.Black,
                Offset((start + x * scale).toFloat(), (start + y * scale).toFloat()), square)
        }
    }
}

@Composable
internal fun Corners(modifier: Modifier, color: Color) {
    Canvas(modifier) {
        val d = size.minDimension
        val arm = d * .125f
        val r = arm / 2
        val path = Path().apply {
            moveTo(0f, arm)
            lineTo(0f, r)
            quadraticTo(0f, 0f, r, 0f)
            lineTo(arm, 0f)
        }
        repeat(4) { rotate(90f * it) {
            if (color == Color.White) {
                drawPath(path, Color.Black.copy(alpha = .38f), style = Stroke(5.dp.toPx(), cap = StrokeCap.Round))
            }
            drawPath(path, color, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
        } }
    }
}
