package kmp.bootstrap.appkit.hig

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/*
 * Progress shown as a ring (like the Fitness app) or a capsule bar. `value` is 0..1; `null` means "unknown" and draws only the
 * track — never a fake 0. Values outside 0..1 are clamped (see HigLogic.progressFraction).
 */

/**
 * A ring that fills clockwise from the top. [center] draws inside it (usually the number). The track uses the fill color so it
 * reads on any card, tinted or not.
 */
@Composable
fun HigProgressRing(
    value: Float?, color: Color, modifier: Modifier = Modifier, size: Dp = 58.dp, stroke: Dp = 6.dp,
    track: Color = H.colors.fill, center: (@Composable BoxScope.() -> Unit)? = null,
) {
    val fraction = HigLogic.progressFraction(value)
    Box(
        modifier.size(size).semantics { progressBarRangeInfo = ProgressBarRangeInfo(fraction ?: 0f, 0f..1f) },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(size)) {
            val w = stroke.toPx(); val inset = w / 2
            val arc = Size(this.size.width - w, this.size.height - w)
            drawArc(track, 0f, 360f, false, Offset(inset, inset), arc, style = Stroke(w, cap = StrokeCap.Round))
            if (fraction != null && fraction > 0f) {
                drawArc(color, -90f, 360f * fraction, false, Offset(inset, inset), arc, style = Stroke(w, cap = StrokeCap.Round))
            }
        }
        center?.invoke(this)
    }
}

/** A capsule progress bar. [thin] = 6dp (a component of a total), otherwise 10dp. */
@Composable
fun HigProgressBar(value: Float?, color: Color, modifier: Modifier = Modifier, thin: Boolean = false, track: Color = H.colors.fill) {
    val fraction = HigLogic.progressFraction(value)
    val height = if (thin) 6.dp else 10.dp
    Box(
        modifier.fillMaxWidth().height(height).clip(HigShapes.capsule).background(track)
            .semantics { progressBarRangeInfo = ProgressBarRangeInfo(fraction ?: 0f, 0f..1f) },
    ) {
        if (fraction != null && fraction > 0f) Box(Modifier.fillMaxWidth(fraction).height(height).clip(HigShapes.capsule).background(color))
    }
}
