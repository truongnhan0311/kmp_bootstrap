package kmp.bootstrap.appkit.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/*
 * Tailwind/Bootstrap-style layout helpers to build screens like writing TSX:
 *
 *     React (TSX)                               Compose (this kit)
 *     <div className="flex flex-col gap-3">     Stack(gap = 3) { … }
 *     <div className="flex items-center gap-2"> Inline(gap = 2) { … }
 *     <div className="grid grid-cols-2 gap-3">  Grid(columns = 2, gap = 3) { cell { … }; cell { … } }
 *     className="p-4 rounded-lg border bg-card" Modifier.p(4).cardStyle()
 *     <Button variant="outline" size="sm">      AppButton("Save", onClick, variant = ButtonVariant.Outline, size = ButtonSize.Sm)
 *
 * Spacing scale: 1 unit = 4dp (like Tailwind) → `p(4)` = 16dp, `gap = 3` = 12dp.
 * Every color comes from theme tokens (A.colors), so changing the theme changes everything — no hard-coded colors here.
 */

/** Spacing unit: n × 4dp. */
fun space(n: Int): Dp = (n * 4).dp

// ---- Modifier helpers (like className) ----
fun Modifier.p(n: Int) = padding(space(n))
fun Modifier.px(n: Int) = padding(horizontal = space(n))
fun Modifier.py(n: Int) = padding(vertical = space(n))
fun Modifier.pt(n: Int) = padding(top = space(n))
fun Modifier.pb(n: Int) = padding(bottom = space(n))
fun Modifier.pl(n: Int) = padding(start = space(n))
fun Modifier.pr(n: Int) = padding(end = space(n))
fun Modifier.wFull() = fillMaxWidth()
fun Modifier.onTap(onClick: (() -> Unit)?) = if (onClick != null) clickable(onClick = onClick) else this

/** Corner radius scale: Sm 6 · Md 10 · Lg 14 · Xl 20 · Full round. */
enum class Radius(val dp: Dp) { None(0.dp), Sm(6.dp), Md(10.dp), Lg(14.dp), Xl(20.dp), Full(999.dp) }
fun Modifier.rounded(radius: Radius = Radius.Md) = clip(RoundedCornerShape(radius.dp))

@Composable fun Modifier.bgBackground() = background(A.colors.background)
@Composable fun Modifier.bgCard() = background(A.colors.card)
@Composable fun Modifier.bgMuted() = background(A.colors.muted)
@Composable fun Modifier.bgPrimary() = background(A.colors.primary)
@Composable fun Modifier.bgColor(color: Color) = background(color)

/** A thin `border`-colored outline (or a color you pick), rounded by [radius]. */
@Composable fun Modifier.bordered(radius: Radius = Radius.Md, color: Color = A.colors.border, width: Dp = 1.dp) = border(BorderStroke(width, color), RoundedCornerShape(radius.dp))

/** The shadcn card look: `card` background, `border` outline, [radius] corners — for any block that should look like a card. */
@Composable fun Modifier.cardStyle(radius: Radius = Radius.Lg) = rounded(radius).bgCard().bordered(radius)

// ---- layout blocks ----

/** `flex flex-col gap-N`: vertical stack, [gap] apart. */
@Composable
fun Stack(modifier: Modifier = Modifier, gap: Int = 3, align: Alignment.Horizontal = Alignment.Start, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier, verticalArrangement = Arrangement.spacedBy(space(gap)), horizontalAlignment = align, content = content)

/** `flex items-center gap-N`: horizontal row, vertically centered by default. [spread] = `justify-between`. */
@Composable
fun Inline(modifier: Modifier = Modifier, gap: Int = 2, align: Alignment.Vertical = Alignment.CenterVertically, spread: Boolean = false, content: @Composable RowScope.() -> Unit) =
    Row(modifier, horizontalArrangement = if (spread) Arrangement.SpaceBetween else Arrangement.spacedBy(space(gap)), verticalAlignment = align, content = content)

/** `flex flex-wrap gap-N`: horizontal, wrapping when out of room (badges, chips). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Wrap(modifier: Modifier = Modifier, gap: Int = 2, content: @Composable () -> Unit) =
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(space(gap)), verticalArrangement = Arrangement.spacedBy(space(gap))) { content() }

class GridScope { internal val cells = mutableListOf<@Composable () -> Unit>(); fun cell(content: @Composable () -> Unit) { cells += content } }

/** `grid grid-cols-N gap-M`: an even grid of [columns] columns; a short last row leaves empty cells. */
@Composable
fun Grid(columns: Int, modifier: Modifier = Modifier, gap: Int = 3, content: GridScope.() -> Unit) {
    require(columns >= 1) { "columns must be >= 1" }
    val cells = GridScope().apply(content).cells
    Column(modifier, verticalArrangement = Arrangement.spacedBy(space(gap))) {
        cells.chunked(columns).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(space(gap))) {
                row.forEach { cell -> Box(Modifier.weight(1f)) { cell() } }
                repeat(columns - row.size) { Box(Modifier.weight(1f)) }
            }
        }
    }
}

/** Centers the content in its parent. */
@Composable fun Center(modifier: Modifier = Modifier, content: @Composable () -> Unit) = Box(modifier, contentAlignment = Alignment.Center) { content() }

/** Limits the width and centers (tablet / desktop): content never stretches beyond [maxWidth]. */
@Composable
fun Container(modifier: Modifier = Modifier, maxWidth: Dp = 640.dp, content: @Composable ColumnScope.() -> Unit) =
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) { Column(modifier.widthIn(max = maxWidth).fillMaxWidth(), content = content) }

/** A thin horizontal line. */
@Composable fun Divider(modifier: Modifier = Modifier) = Box(modifier.fillMaxWidth().height(1.dp).background(A.colors.border))
