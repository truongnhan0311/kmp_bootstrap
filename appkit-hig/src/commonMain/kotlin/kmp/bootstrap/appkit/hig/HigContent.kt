package kmp.bootstrap.appkit.hig

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kmp.bootstrap.appkit.SvgIcon
import kmp.bootstrap.appkit.ui.AppIcons

/*
 * Content blocks between the list primitives and a whole screen: a card (one inset-grouped block with an optional header row),
 * a stat (value + caption), an empty state, and a month calendar in the style of the iOS Calendar app.
 * Like the rest of the kit, every visible string is a parameter: take it from the app's Language/Msg.
 */

// ───────────────────────────── Card ─────────────────────────────

/**
 * One rounded block (26dp, the iOS 26 inset-grouped look) for a feed item or a summary. [header] is a row above a hairline,
 * for example an avatar, a name and a time; it gets its own [onHeaderClick] so tapping the author does not open the item.
 * [onClick] opens the item. The card does not add an outer margin: place it in a padded column.
 * [background] defaults to the grouped cell color; pass an opaque color to tint a card by its content (for example a load level).
 * [backgroundBrush] (a gradient, for example strong at the top and fading to the cell color) is drawn instead when given.
 * [tint] is the shortcut for the usual gradient: [higFade] of that color at [tintStrength] (0..1).
 */
@Composable
fun HigCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    header: (@Composable RowScope.() -> Unit)? = null,
    onHeaderClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(horizontal = HigMetrics.margin, vertical = 14.dp),
    background: Color = H.colors.secondaryGroupedBackground,
    backgroundBrush: Brush? = null,
    tint: Color? = null,
    tintStrength: Float = 0.5f,
    content: @Composable ColumnScope.() -> Unit,
) {
    val brush = backgroundBrush ?: tint?.let { higFade(it, tintStrength, background) }
    Column(
        modifier.fillMaxWidth().clip(HigShapes.section)
            .then(if (brush != null) Modifier.background(brush) else Modifier.background(background))
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier),
    ) {
        if (header != null) {
            Row(
                Modifier.fillMaxWidth()
                    .then(if (onHeaderClick != null) Modifier.clickable(role = Role.Button, onClick = onHeaderClick) else Modifier)
                    .padding(start = HigMetrics.margin, end = 12.dp, top = 14.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                content = header,
            )
            Hairline(HigMetrics.margin)
        }
        Column(Modifier.padding(contentPadding), content = content)
    }
}

/**
 * A top-to-bottom fade from [hue] to [base] (the cell color), like the cards of the Fitness app. [strength] 0..1 sets how
 * strong the top is (18% to 50% of the hue over the base). For a quick read of a state; not a data encoding to measure by.
 */
fun higFade(hue: Color, strength: Float, base: Color): Brush {
    val s = strength.coerceIn(0f, 1f)
    return Brush.verticalGradient(listOf(hue.copy(alpha = 0.18f + 0.32f * s).over(base), base))
}

// ───────────────────────────── Stat ─────────────────────────────

/**
 * A value with a small caption below it ("12.4 km" over "Distance"). [valueStyle] lets an app keep its own number font
 * (for example a monospaced one); the caption is HIG caption1 in the secondary label color.
 */
@Composable
fun HigStat(
    value: String, label: String, modifier: Modifier = Modifier,
    valueStyle: TextStyle = H.type.title2, valueColor: Color = H.colors.label,
) {
    Column(modifier) {
        HigText(value, style = valueStyle, color = valueColor, maxLines = 1)
        HigText(label, style = H.type.caption1, color = H.colors.secondaryLabel, maxLines = 1)
    }
}

// ───────────────────────────── Empty state ─────────────────────────────

/** Nothing to show yet: a large grey icon, a title, an explanation and one tinted action (all optional except the title). */
@Composable
fun HigEmptyState(
    title: String, modifier: Modifier = Modifier, message: String? = null, icon: SvgIcon? = null,
    actionLabel: String? = null, onAction: (() -> Unit)? = null,
) {
    val c = H.colors
    Column(modifier.fillMaxWidth().padding(vertical = 36.dp, horizontal = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (icon != null) HigIcon(icon, Modifier.padding(bottom = 14.dp), size = 44.dp, color = c.tertiaryLabel)
        HigText(title, style = H.type.title3, color = c.label, textAlign = TextAlign.Center)
        if (message != null) HigText(message, Modifier.padding(top = 6.dp), style = H.type.subheadline, color = c.secondaryLabel, textAlign = TextAlign.Center)
        if (actionLabel != null && onAction != null) HigButton(actionLabel, onAction, Modifier.padding(top = 16.dp), style = HigButtonStyle.Tinted)
    }
}

// ───────────────────────────── Calendar ─────────────────────────────

/**
 * A month grid like the iOS Calendar app: month title with chevrons, weekday letters, hairlines between weeks, today's number
 * in the accent color and the selected day in a filled circle (accent when it is today, label color otherwise).
 *
 * The caller owns the month ([year], [month]) and moves it in [onPrevious]/[onNext], so it can load that month's data.
 * [weekdayLabels] are the 7 labels starting at [firstDayOfWeek] (ISO: 1 = Monday, 7 = Sunday). [dayFooter] draws under a
 * day's number (dots, small bars, a value) and gets the day of month. [weekTrailing] (optional) adds a narrow column at the
 * end of each week (for example a weekly total) and gets the days of that week, `null` for padding cells.
 */
@Composable
fun HigCalendar(
    year: Int,
    month: Int,
    title: String,
    weekdayLabels: List<String>,
    modifier: Modifier = Modifier,
    firstDayOfWeek: Int = 1,
    today: Int? = null,
    selected: Int? = null,
    onSelect: ((Int) -> Unit)? = null,
    onPrevious: (() -> Unit)? = null,
    onNext: (() -> Unit)? = null,
    previousLabel: String? = null,
    nextLabel: String? = null,
    dayFooter: (@Composable (day: Int) -> Unit)? = null,
    weekTrailing: (@Composable (week: List<Int?>) -> Unit)? = null,
    weekTrailingWidth: Dp = 44.dp,
) {
    require(weekdayLabels.size == 7) { "HigCalendar needs 7 weekday labels, got ${weekdayLabels.size}" }
    val c = H.colors
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            HigText(title, Modifier.weight(1f), style = H.type.title2, color = c.label, maxLines = 1)
            if (onPrevious != null) HigIconButton(AppIcons.ChevronLeft, onPrevious, previousLabel, style = HigButtonStyle.Plain, size = 40.dp)
            if (onNext != null) HigIconButton(AppIcons.ChevronRight, onNext, nextLabel, style = HigButtonStyle.Plain, size = 40.dp)
        }
        Row(Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
            weekdayLabels.forEachIndexed { i, label ->
                val weekend = weekendColumn(firstDayOfWeek, i)
                HigText(label, Modifier.weight(1f), style = H.type.caption1.copy(fontWeight = FontWeight.SemiBold),
                    color = if (weekend) c.tertiaryLabel else c.secondaryLabel, textAlign = TextAlign.Center, maxLines = 1)
            }
            if (weekTrailing != null) Box(Modifier.size(weekTrailingWidth, 1.dp))
        }
        HigLogic.monthGrid(year, month, firstDayOfWeek).chunked(7).forEach { week ->
            Hairline()
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.Top) {
                week.forEachIndexed { i, day ->
                    Column(
                        Modifier.weight(1f).heightIn(min = 52.dp)
                            .then(if (day != null && onSelect != null) Modifier.clickable(role = Role.Button) { onSelect(day) } else Modifier),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        if (day != null) {
                            val isToday = day == today
                            val isSelected = day == selected
                            val circle = when { isSelected && isToday -> c.accent; isSelected -> c.label; else -> Color.Transparent }
                            val number = when {
                                isSelected -> readableOn(circle)
                                isToday -> c.accent
                                weekendColumn(firstDayOfWeek, i) -> c.secondaryLabel
                                else -> c.label
                            }
                            Box(Modifier.size(32.dp).clip(CircleShape).background(circle), contentAlignment = Alignment.Center) {
                                HigText(day.toString(), style = H.type.callout.copy(fontWeight = if (isToday || isSelected) FontWeight.SemiBold else FontWeight.Normal),
                                    color = number, maxLines = 1)
                            }
                            if (dayFooter != null) Box(Modifier.padding(top = 3.dp), contentAlignment = Alignment.Center) { dayFooter(day) }
                        }
                    }
                }
                // Same height as the day circle, so the week value lines up with the numbers.
                if (weekTrailing != null) Box(Modifier.size(weekTrailingWidth, 32.dp), contentAlignment = Alignment.Center) { weekTrailing(week) }
            }
        }
    }
}

/** Saturday and Sunday columns are drawn quieter, like iOS. */
private fun weekendColumn(firstDayOfWeek: Int, column: Int): Boolean = ((firstDayOfWeek - 1 + column) % 7 + 1) >= 6
