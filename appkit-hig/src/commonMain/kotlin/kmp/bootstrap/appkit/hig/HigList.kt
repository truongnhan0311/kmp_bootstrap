package kmp.bootstrap.appkit.hig

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kmp.bootstrap.appkit.SvgIcon
import kmp.bootstrap.appkit.ui.AppIcons
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

// ───────────────────────────── Section ─────────────────────────────

/** InsetGrouped = 26dp-rounded cards inset from the edges (iOS 26 Settings). Grouped = full width with lines. Plain = a plain list. */
enum class HigSectionStyle { InsetGrouped, Grouped, Plain }

/** Collects the rows of a section — used like LazyListScope: `row(...)`, `item { }`. */
class HigSectionScope internal constructor() {
    internal val items = mutableListOf<SectionItem>()

    /** A custom cell. [separatorInset] = the indent of the line below (aligned with the text). */
    fun item(separatorInset: Dp = HigMetrics.margin, content: @Composable () -> Unit) { items += SectionItem(separatorInset, content) }

    /** A standard row — see [HigRow]. */
    fun row(
        title: String, subtitle: String? = null, value: String? = null, icon: SvgIcon? = null, iconBackground: Color? = null,
        chevron: Boolean = false, destructive: Boolean = false, onClick: (() -> Unit)? = null,
        trailing: (@Composable () -> Unit)? = null,
        leading: (@Composable () -> Unit)? = null, leadingWidth: Dp = 30.dp,
    ) = item(
        when {
            leading != null -> HigMetrics.margin + leadingWidth + 14.dp
            icon != null -> RowIconInset
            else -> HigMetrics.margin
        },
    ) {
        HigRow(title, subtitle = subtitle, value = value, icon = icon, iconBackground = iconBackground, chevron = chevron,
            destructive = destructive, onClick = onClick, trailing = trailing, leading = leading)
    }
}

internal class SectionItem(val separatorInset: Dp, val content: @Composable () -> Unit)

private val RowIconInset = HigMetrics.margin + 30.dp + 14.dp

/**
 * A section as a Column (short lists, settings screens). Long lists: use [higSection] inside a LazyColumn.
 * [margin] = the outer side margin of an inset-grouped section (0.dp when the parent already pads its content).
 */
@Composable
fun HigSection(
    modifier: Modifier = Modifier, header: String? = null, footer: String? = null,
    style: HigSectionStyle = HigSectionStyle.InsetGrouped, margin: Dp = HigMetrics.margin, content: HigSectionScope.() -> Unit,
) {
    val items = HigSectionScope().apply(content).items
    Column(modifier.fillMaxWidth()) {
        if (header != null) SectionHeader(header, style, margin)
        items.forEachIndexed { i, it -> SectionCell(it, i == 0, i == items.lastIndex, style, margin) }
        if (footer != null) SectionFooter(footer, style, margin)
        Spacer(Modifier.height(if (style == HigSectionStyle.Plain) 0.dp else 20.dp))
    }
}

/** A section inside a LazyColumn: each row is a lazy item, corners rounded on the first/last rows. */
fun LazyListScope.higSection(
    key: Any? = null, header: String? = null, footer: String? = null,
    style: HigSectionStyle = HigSectionStyle.InsetGrouped, margin: Dp = HigMetrics.margin, content: HigSectionScope.() -> Unit,
) {
    val items = HigSectionScope().apply(content).items
    if (header != null) item(key = key?.let { "$it#header" }) { SectionHeader(header, style, margin) }
    items(items.size, key = key?.let { k -> { i: Int -> "$k#$i" } }) { i -> SectionCell(items[i], i == 0, i == items.lastIndex, style, margin) }
    item(key = key?.let { "$it#footer" }) {
        if (footer != null) SectionFooter(footer, style, margin)
        Spacer(Modifier.height(if (style == HigSectionStyle.Plain) 0.dp else 20.dp))
    }
}

@Composable
private fun SectionHeader(text: String, style: HigSectionStyle, margin: Dp) {
    val c = H.colors
    val pad = if (style == HigSectionStyle.InsetGrouped) margin + HigMetrics.margin else HigMetrics.margin
    HigText(
        text, Modifier.padding(start = pad, end = pad, top = 6.dp, bottom = 7.dp),
        style = if (style == HigSectionStyle.Plain) H.type.headline else H.type.footnote.copy(fontWeight = FontWeight.SemiBold),
        color = if (style == HigSectionStyle.Plain) c.label else c.secondaryLabel,
    )
}

@Composable
private fun SectionFooter(text: String, style: HigSectionStyle, margin: Dp) {
    val pad = if (style == HigSectionStyle.InsetGrouped) margin + HigMetrics.margin else HigMetrics.margin
    HigText(text, Modifier.padding(start = pad, end = pad, top = 7.dp), style = H.type.footnote, color = H.colors.secondaryLabel)
}

@Composable
private fun SectionCell(item: SectionItem, first: Boolean, last: Boolean, style: HigSectionStyle, margin: Dp) {
    val c = H.colors
    val r = 26.dp
    val shape: Shape = when {
        style != HigSectionStyle.InsetGrouped -> RectangleShape
        first && last -> RoundedCornerShape(r)
        first -> RoundedCornerShape(topStart = r, topEnd = r)
        last -> RoundedCornerShape(bottomStart = r, bottomEnd = r)
        else -> RectangleShape
    }
    val bg = if (style == HigSectionStyle.Plain) c.background else c.secondaryGroupedBackground
    Column(
        Modifier.fillMaxWidth()
            .padding(horizontal = if (style == HigSectionStyle.InsetGrouped) margin else 0.dp)
            .clip(shape).background(bg)
    ) {
        if (first && style == HigSectionStyle.Grouped) Hairline(0.dp)
        item.content()
        if (!last) Hairline(item.separatorInset)
        else if (style != HigSectionStyle.InsetGrouped) Hairline(0.dp)
    }
}

/** A 0.5dp line, indented by [start]. */
@Composable
fun Hairline(start: Dp = 0.dp, modifier: Modifier = Modifier) =
    Box(modifier.padding(start = start).fillMaxWidth().height(HigMetrics.hairline).background(H.colors.separator))

// ───────────────────────────── Row ─────────────────────────────

/**
 * A standard iOS table row: a 7dp-rounded square icon on a colored tile (like Settings), title + subtitle, a grey value on the right, a › chevron.
 * [trailing] replaces the right side (e.g. [HigSwitch]); [leading] replaces the icon tile (e.g. an avatar).
 */
@Composable
fun HigRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    value: String? = null,
    icon: SvgIcon? = null,
    iconBackground: Color? = null,
    chevron: Boolean = false,
    destructive: Boolean = false,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
) {
    val c = H.colors
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Row(
        modifier.fillMaxWidth().heightIn(min = HigMetrics.rowMinHeight)
            .background(if (pressed) c.system.gray4.copy(alpha = 0.6f) else Color.Transparent)
            .then(if (onClick != null) Modifier.clickable(interaction, null, role = Role.Button, onClick = onClick) else Modifier)
            .padding(horizontal = HigMetrics.margin, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (leading != null) leading()
        else if (icon != null) {
            if (iconBackground != null) {
                Box(Modifier.size(30.dp).clip(RoundedCornerShape(7.dp)).background(iconBackground), contentAlignment = Alignment.Center) {
                    HigIcon(icon, size = 18.dp, color = readableOn(iconBackground))
                }
            } else Box(Modifier.size(30.dp), contentAlignment = Alignment.Center) { HigIcon(icon, size = 22.dp, color = c.accent) }
        }
        Column(Modifier.weight(1f)) {
            HigText(title, color = if (destructive) c.destructive else c.label, maxLines = 2)
            if (subtitle != null) HigText(subtitle, style = H.type.subheadline, color = c.secondaryLabel, maxLines = 2)
        }
        if (trailing != null) trailing()
        else if (value != null) HigText(value, color = c.secondaryLabel, maxLines = 1)
        if (chevron) HigIcon(AppIcons.ChevronRight, size = 16.dp, color = c.tertiaryLabel)
    }
}

// ───────────────────────────── Swipe row ─────────────────────────────

/** One swipe action. [label] is always required (read by screen readers, shown under the icon when there is room). */
data class HigSwipeAction(val label: String, val color: Color, val icon: SvgIcon? = null, val onClick: () -> Unit)

/**
 * A Mail/Reminders-style swipe row: swipe right reveals [startActions], swipe left reveals [endActions]. Releasing past 60% of the width
 * (with [fullSwipe]) runs that side's first action. Screen readers see the actions as custom actions.
 */
@Composable
fun HigSwipeRow(
    modifier: Modifier = Modifier,
    startActions: List<HigSwipeAction> = emptyList(),
    endActions: List<HigSwipeAction> = emptyList(),
    fullSwipe: Boolean = true,
    actionWidth: Dp = 74.dp,
    background: Color = H.colors.secondaryGroupedBackground,
    content: @Composable () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val offset = remember { Animatable(0f) }
    val density = LocalDensity.current
    val actionPx = with(density) { actionWidth.toPx() }
    val startW = startActions.size * actionPx
    val endW = endActions.size * actionPx
    val anim = spring<Float>(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)
    BoxWithConstraints(
        modifier.fillMaxWidth().clip(RectangleShape).semantics {
            customActions = (startActions + endActions).map { a -> CustomAccessibilityAction(a.label) { a.onClick(); true } }
        }
    ) {
        val rowW = with(density) { maxWidth.toPx() }
        fun close() = scope.launch { offset.animateTo(0f, anim) }
        val o = offset.value
        if (o > 0f && startActions.isNotEmpty()) SwipeActions(startActions, o, rowW, start = true, fullSwipe) { a -> a.onClick(); close() }
        if (o < 0f && endActions.isNotEmpty()) SwipeActions(endActions, -o, rowW, start = false, fullSwipe) { a -> a.onClick(); close() }
        Box(
            Modifier.offset { IntOffset(offset.value.roundToInt(), 0) }
                .background(background)
                .draggable(
                    rememberDraggableState { d ->
                        val raw = offset.value + d
                        val limited = when {
                            raw > 0 && startW == 0f -> 0f
                            raw < 0 && endW == 0f -> 0f
                            !fullSwipe && raw > 0 -> HigLogic.rubberBand(raw, startW)
                            !fullSwipe && raw < 0 -> HigLogic.rubberBand(raw, endW)
                            else -> raw.coerceIn(-rowW, rowW)
                        }
                        scope.launch { offset.snapTo(limited) }
                    },
                    Orientation.Horizontal,
                    onDragStopped = { v ->
                        when (HigLogic.settleSwipe(offset.value, v, rowW, startW, endW, allowFullSwipe = fullSwipe)) {
                            HigLogic.SwipeAnchor.Closed -> offset.animateTo(0f, anim)
                            HigLogic.SwipeAnchor.StartOpen -> offset.animateTo(startW, anim)
                            HigLogic.SwipeAnchor.EndOpen -> offset.animateTo(-endW, anim)
                            HigLogic.SwipeAnchor.FullStart -> { offset.animateTo(rowW, tween(180)); startActions.first().onClick(); offset.snapTo(0f) }
                            HigLogic.SwipeAnchor.FullEnd -> { offset.animateTo(-rowW, tween(180)); endActions.first().onClick(); offset.snapTo(0f) }
                        }
                    },
                )
        ) {
            content()
            // Open row: a tap on the content only closes the row (like iOS) and never reaches the content.
            if (o != 0f) Box(Modifier.matchParentSize().clickable(remember { MutableInteractionSource() }, null) { close() })
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.BoxScope.SwipeActions(
    actions: List<HigSwipeAction>, revealed: Float, rowW: Float, start: Boolean, fullSwipe: Boolean, onClick: (HigSwipeAction) -> Unit,
) {
    val density = LocalDensity.current
    val full = fullSwipe && revealed > rowW * 0.6f
    Row(
        Modifier.matchParentSize(),
        horizontalArrangement = if (start) Arrangement.Start else Arrangement.End,
    ) {
        val ordered = if (start) actions else actions.reversed()
        // Each button takes an equal share of the revealed area; full swipe → the first button takes it all.
        ordered.forEach { a ->
            val isPrimary = a === actions.first()
            val w = when {
                full -> if (isPrimary) revealed else 0f
                else -> revealed / actions.size
            }
            if (w > 0f) {
                Box(
                    Modifier.width(with(density) { w.toDp() }).fillMaxHeight().background(a.color)
                        .clickable(role = Role.Button) { onClick(a) },
                    contentAlignment = if (full) (if (start) Alignment.CenterEnd else Alignment.CenterStart) else Alignment.Center,
                ) {
                    CompositionLocalProvider(LocalHigContentColor provides readableOn(a.color)) {
                        Column(Modifier.padding(horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            if (a.icon != null) HigIcon(a.icon, size = 20.dp)
                            HigText(a.label, style = H.type.caption1.copy(fontWeight = FontWeight.Medium), maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}
