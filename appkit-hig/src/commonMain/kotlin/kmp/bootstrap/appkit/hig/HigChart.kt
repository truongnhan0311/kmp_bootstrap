package kmp.bootstrap.appkit.hig

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/*
 * Chart helpers in the style of the Health app: a summary header above the plot, a smooth line that never invents values,
 * and the grid/axis look. The plot itself stays in the app (its scales and meaning are the app's business); these pieces
 * only make every chart in an app look the same.
 */

/**
 * The block above a chart, like Health: a small [label] (with an optional series [color] dot), the [value] large with its
 * [unit], and a [caption] below (the date or range the value belongs to). [valueStyle] lets an app keep its number font.
 */
@Composable
fun HigChartHeader(
    label: String, value: String, modifier: Modifier = Modifier, unit: String? = null, caption: String? = null,
    color: Color? = null, valueColor: Color = H.colors.label, valueStyle: TextStyle = H.type.title1,
) {
    val c = H.colors
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (color != null) androidx.compose.foundation.layout.Box(Modifier.padding(end = 6.dp).size(8.dp).clip(CircleShape).background(color))
            HigText(label, style = H.type.footnote.copy(fontWeight = FontWeight.SemiBold), color = c.secondaryLabel, maxLines = 1)
        }
        Row(verticalAlignment = Alignment.Bottom) {
            HigText(value, style = valueStyle, color = valueColor, maxLines = 1)
            if (unit != null) HigText(unit, Modifier.padding(start = 4.dp, bottom = 4.dp), style = H.type.subheadline, color = c.secondaryLabel, maxLines = 1)
        }
        if (caption != null) HigText(caption, style = H.type.footnote, color = c.secondaryLabel, maxLines = 1)
    }
}

/**
 * Appends a smooth line through [points] to this path (monotone cubic, see [HigLogic.monotoneTangents]): no bumps above a
 * peak or below a valley that are not in the data. `null` points break the line, so a missing day is a gap, not a fake value.
 * Points must go left to right.
 */
fun Path.smoothLine(points: List<Offset?>) {
    var run = mutableListOf<Offset>()
    fun flush() {
        if (run.size == 1) { moveTo(run[0].x, run[0].y); lineTo(run[0].x, run[0].y) }
        if (run.size >= 2) {
            val xs = FloatArray(run.size) { run[it].x }
            val ys = FloatArray(run.size) { run[it].y }
            val m = HigLogic.monotoneTangents(xs, ys)
            moveTo(xs[0], ys[0])
            for (k in 0 until run.size - 1) {
                val dx = (xs[k + 1] - xs[k]) / 3f
                cubicTo(xs[k] + dx, ys[k] + m[k] * dx, xs[k + 1] - dx, ys[k + 1] - m[k + 1] * dx, xs[k + 1], ys[k + 1])
            }
        }
        run = mutableListOf()
    }
    points.forEach { if (it == null) flush() else run += it }
    flush()
}

/** The look shared by HIG charts: hairline grid, dashed guides, axis text. */
object HigChartDefaults {
    /** Grid line color: the separator, so the grid recedes behind the data. */
    val gridColor: Color @Composable get() = H.colors.separator

    /** Dashed guide lines (targets, thresholds) and the selection rule. */
    fun dash(density: Float): PathEffect = PathEffect.dashPathEffect(floatArrayOf(3f * density, 3f * density))

    /** Axis labels: caption2 in the secondary label color. */
    val axisText: TextStyle @Composable get() = H.type.caption2.copy(color = H.colors.secondaryLabel)
}

/**
 * Scrubbing: touch or drag across a plot to pick a data point. [onIndex] gets the point under the finger
 * ([HigLogic.scrubIndex]); [onPress] is `true` while the finger is down (to dim the other points). The plot runs from
 * [plotStart] to the width minus [plotEnd]. Several charts that share [count] and the same insets line up, so one selection
 * can drive them all.
 */
fun Modifier.chartScrub(
    count: Int, onIndex: (Int) -> Unit, onPress: (Boolean) -> Unit = {}, plotStart: androidx.compose.ui.unit.Dp = 0.dp,
    plotEnd: androidx.compose.ui.unit.Dp = 0.dp,
): Modifier = if (count <= 0) this else pointerInput(count) {
    awaitEachGesture {
        val down = awaitFirstDown()
        val start = plotStart.toPx()
        val width = size.width - start - plotEnd.toPx()
        onPress(true)
        onIndex(HigLogic.scrubIndex(down.position.x, start, width, count))
        do {
            val event = awaitPointerEvent()
            event.changes.firstOrNull()?.let { onIndex(HigLogic.scrubIndex(it.position.x, start, width, count)) }
        } while (event.changes.any { it.pressed })
        onPress(false)
    }
}

/** Draws an axis label right-aligned at [rightX] and vertically centered on [centerY] (use [HigChartDefaults.axisText]). */
fun DrawScope.drawAxisLabel(measurer: TextMeasurer, text: String, rightX: Float, centerY: Float, style: TextStyle) {
    val layout = measurer.measure(text, style)
    drawText(layout, topLeft = Offset(rightX - layout.size.width, centerY - layout.size.height / 2f))
}
