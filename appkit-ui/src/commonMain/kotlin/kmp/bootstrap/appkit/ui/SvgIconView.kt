package kmp.bootstrap.appkit.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kmp.bootstrap.appkit.SvgIcon
import kmp.bootstrap.appkit.SvgParser

/*
 * Draws an SVG icon in one theme color (like `stroke="currentColor"` on the web):
 *
 *     AppIcon(AppIcons.Home)                                          // 20dp, text color
 *     AppIcon(AppIcons.Search, size = 24.dp, color = A.colors.primary)
 *     AppIcon(SvgParser.parse(svgString))                             // any SVG obtained at runtime (from the server, config)
 *     AppButton("Add", onClick, icon = AppIcons.Plus)                 // a button with an icon
 *     TabItem("home", "Home", AppIcons.Home)                          // a tab with an icon
 *
 * Adding icons: drop .svg files into appkit-ui/icons (or your app's icon folder) and run tools/svg-to-kotlin.mjs — see docs/ui.md.
 */
@Composable
fun AppIcon(icon: SvgIcon, modifier: Modifier = Modifier, size: Dp = 20.dp, color: Color = A.colors.foreground, strokeWidth: Float? = null) {
    // Parse paths once per icon (PathParser costs more than redrawing).
    val paths = remember(icon) { icon.elements.map { e -> PathParser().parsePathString(e.pathData).toPath().also { it.fillType = if (e.evenOdd) PathFillType.EvenOdd else PathFillType.NonZero } } }
    Canvas(modifier.size(size)) {
        val s = this.size.width / icon.viewBox
        withTransform({ scale(s, s, pivot = Offset.Zero) }) {
            icon.elements.forEachIndexed { i, e ->
                if (e.fill) drawPath(paths[i], color, style = Fill)
                if (e.stroke) drawPath(paths[i], color, style = Stroke(
                    width = strokeWidth ?: e.strokeWidth,
                    cap = if (e.round) StrokeCap.Round else StrokeCap.Butt, join = if (e.round) StrokeJoin.Round else StrokeJoin.Miter,
                ))
            }
        }
    }
}

/** Builds an icon from an SVG string (cached by string). */
@Composable
fun AppIcon(svg: String, modifier: Modifier = Modifier, size: Dp = 20.dp, color: Color = A.colors.foreground) =
    AppIcon(remember(svg) { SvgParser.parse(svg) }, modifier, size, color)
