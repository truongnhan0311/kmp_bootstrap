package kmp.bootstrap.appkit.hig

import kotlin.math.abs
import kotlin.math.roundToInt

/*
 * Pure logic of the HIG controls — kept out of @Composable so tests run on the JVM without building UI.
 */
object HigLogic {
    /** The segment under x-coordinate [x] (px) in a control [width] wide with [count] equal segments. Clamped to 0..count-1. */
    fun segmentAt(x: Float, width: Float, count: Int): Int {
        require(count > 0) { "segment count must be > 0" }
        if (width <= 0f) return 0
        return (x / (width / count)).toInt().coerceIn(0, count - 1)
    }

    /** The thumb position (0..count-1, fractional) while dragging: the selected segment + the offset, clamped at both ends. */
    fun thumbPosition(selected: Int, dragPx: Float, segmentWidth: Float, count: Int): Float {
        if (segmentWidth <= 0f) return selected.toFloat()
        return (selected + dragPx / segmentWidth).coerceIn(0f, (count - 1).toFloat())
    }

    /** Released: snap to the nearest segment. */
    fun settleSegment(position: Float, count: Int): Int = position.roundToInt().coerceIn(0, count - 1)

    /** A stepper step (−/+), clamped to [min]..[max]. */
    fun step(value: Double, delta: Double, min: Double, max: Double): Double = (value + delta).coerceIn(min, max)

    /** The slider value at x-coordinate [x] on a track [width] wide; with [steps] > 0 it snaps to evenly spaced stops. */
    fun sliderValueAt(x: Float, width: Float, range: ClosedFloatingPointRange<Float>, steps: Int = 0): Float {
        if (width <= 0f) return range.start
        val f = (x / width).coerceIn(0f, 1f)
        val snapped = if (steps > 0) (f * (steps + 1)).roundToInt() / (steps + 1).toFloat() else f
        return range.start + snapped * (range.endInclusive - range.start)
    }

    /** The 0..1 fraction of [value] in [range]. */
    fun fraction(value: Float, range: ClosedFloatingPointRange<Float>): Float {
        val span = range.endInclusive - range.start
        return if (span == 0f) 0f else ((value - range.start) / span).coerceIn(0f, 1f)
    }

    /**
     * The navigation bar's large title: 0 = fully shown, 1 = collapsed into the small bar.
     * [scrolledPx] = the content scroll, [collapsePx] = the height of the large-title area.
     */
    fun largeTitleCollapse(scrolledPx: Float, collapsePx: Float): Float =
        if (collapsePx <= 0f) 1f else (scrolledPx / collapsePx).coerceIn(0f, 1f)

    /** The small centered title fades in during the second half of the collapse (like UIKit). */
    fun inlineTitleAlpha(collapse: Float): Float = ((collapse - 0.5f) * 2f).coerceIn(0f, 1f)

    /** Where a swipe row settles on release. */
    enum class SwipeAnchor { Closed, StartOpen, EndOpen, FullStart, FullEnd }

    /**
     * Decides what happens when a swipe row is released.
     * [offset] > 0 = dragged right (revealing the start actions). [startWidth]/[endWidth] = the width of the button areas (0 = none).
     * Dragging past [fullSwipeFraction] of the row width → runs the first action (full swipe), like iOS Mail.
     * A strong velocity in one direction opens/closes that way even before halfway.
     */
    fun settleSwipe(
        offset: Float, velocity: Float, rowWidth: Float, startWidth: Float, endWidth: Float,
        fullSwipeFraction: Float = 0.6f, flingVelocity: Float = 600f, allowFullSwipe: Boolean = true,
    ): SwipeAnchor {
        if (offset > 0f && startWidth > 0f) {
            if (allowFullSwipe && offset > rowWidth * fullSwipeFraction) return SwipeAnchor.FullStart
            if (velocity > flingVelocity) return SwipeAnchor.StartOpen
            if (velocity < -flingVelocity) return SwipeAnchor.Closed
            return if (offset > startWidth / 2) SwipeAnchor.StartOpen else SwipeAnchor.Closed
        }
        if (offset < 0f && endWidth > 0f) {
            if (allowFullSwipe && -offset > rowWidth * fullSwipeFraction) return SwipeAnchor.FullEnd
            if (velocity < -flingVelocity) return SwipeAnchor.EndOpen
            if (velocity > flingVelocity) return SwipeAnchor.Closed
            return if (-offset > endWidth / 2) SwipeAnchor.EndOpen else SwipeAnchor.Closed
        }
        return SwipeAnchor.Closed
    }

    /** Dragging past the button area slows down (rubber band), like UIScrollView. */
    fun rubberBand(offset: Float, limit: Float, coefficient: Float = 0.55f): Float {
        val over = abs(offset) - limit
        if (over <= 0f || limit <= 0f) return offset
        val damped = limit + (1f - 1f / (over * coefficient / limit + 1f)) * limit
        return if (offset < 0) -damped else damped
    }

    /** A wheel picker column: the item nearest the center for scroll [scrollPx] and item height [itemPx]. */
    fun wheelIndex(scrollPx: Float, itemPx: Float, count: Int): Int =
        if (itemPx <= 0f || count == 0) 0 else (scrollPx / itemPx).roundToInt().coerceIn(0, count - 1)

    /** Bottom sheet: released after dragging past 1/4 of its height, or flung down faster than [flingPx]/s → close. */
    fun sheetShouldDismiss(dragPx: Float, velocity: Float, heightPx: Float, flingPx: Float): Boolean =
        dragPx > heightPx / 4 || velocity > flingPx

    /**
     * Material alert: the Cancel action (if any) goes to the dismiss slot, every other action to the confirm slot, in order.
     * Only a Cancel action → it is the single button (never shown twice).
     */
    fun <T> materialAlertButtons(actions: List<T>, isCancel: (T) -> Boolean): Pair<List<T>, T?> {
        val cancel = actions.firstOrNull(isCancel)
        val others = actions.filter { it !== cancel }
        return if (others.isEmpty()) actions.take(1) to null else others to cancel
    }

    /** Days in [month] (1..12) of [year], Gregorian calendar. */
    fun daysInMonth(year: Int, month: Int): Int {
        require(month in 1..12) { "month must be 1..12, was $month" }
        return when (month) {
            2 -> if ((year % 4 == 0 && year % 100 != 0) || year % 400 == 0) 29 else 28
            4, 6, 9, 11 -> 30
            else -> 31
        }
    }

    /** ISO day of week (1 = Monday … 7 = Sunday) of a Gregorian date (Sakamoto's method; no date library needed). */
    fun isoDayOfWeek(year: Int, month: Int, day: Int): Int {
        require(month in 1..12) { "month must be 1..12, was $month" }
        val t = intArrayOf(0, 3, 2, 5, 0, 3, 5, 1, 4, 6, 2, 4)
        val y = if (month < 3) year - 1 else year
        val sunday0 = (y + y / 4 - y / 100 + y / 400 + t[month - 1] + day) % 7
        return if (sunday0 == 0) 7 else sunday0
    }

    /**
     * Cells of a month grid, week by week: `null` pads the days before the 1st and after the last day, so the size is always a
     * multiple of 7. [firstDayOfWeek] is ISO (1 = Monday, 7 = Sunday).
     */
    fun monthGrid(year: Int, month: Int, firstDayOfWeek: Int = 1): List<Int?> {
        require(firstDayOfWeek in 1..7) { "firstDayOfWeek must be 1..7, was $firstDayOfWeek" }
        val lead = (isoDayOfWeek(year, month, 1) - firstDayOfWeek + 7) % 7
        val days = daysInMonth(year, month)
        val cells = List(lead) { null } + (1..days).toList()
        return cells + List((7 - cells.size % 7) % 7) { null }
    }

    /** The month before / after ([year], [month]) as a pair; [delta] may be any number of months. */
    fun shiftMonth(year: Int, month: Int, delta: Int): Pair<Int, Int> {
        val index = year * 12 + (month - 1) + delta
        return index.floorDiv(12) to index.mod(12) + 1
    }

    /**
     * Tangents (dy/dx at each point) for a monotone cubic curve through ([xs], [ys]) — Fritsch–Carlson. Unlike a plain
     * Catmull-Rom spline the curve never overshoots: it stays between neighboring values, keeps flat runs flat and puts
     * peaks exactly on the data. Use it for data where a bump that is not in the data would mislead. [xs] must increase.
     */
    fun monotoneTangents(xs: FloatArray, ys: FloatArray): FloatArray {
        require(xs.size == ys.size) { "xs and ys must have the same size" }
        val n = xs.size
        if (n < 2) return FloatArray(n)
        val delta = FloatArray(n - 1) { k ->
            val dx = xs[k + 1] - xs[k]
            require(dx > 0f) { "xs must be strictly increasing" }
            (ys[k + 1] - ys[k]) / dx
        }
        val m = FloatArray(n)
        m[0] = delta[0]
        m[n - 1] = delta[n - 2]
        for (k in 1 until n - 1) m[k] = if (delta[k - 1] * delta[k] <= 0f) 0f else (delta[k - 1] + delta[k]) / 2f
        for (k in 0 until n - 1) {
            if (delta[k] == 0f) { m[k] = 0f; m[k + 1] = 0f; continue }
            val a = m[k] / delta[k]
            val b = m[k + 1] / delta[k]
            val h = a * a + b * b
            if (h > 9f) {
                val t = 3f / kotlin.math.sqrt(h)
                m[k] = t * a * delta[k]
                m[k + 1] = t * b * delta[k]
            }
        }
        return m
    }

    /** Progress for rings and bars: clamped to 0..1; `null` (unknown) and NaN stay `null` so nothing fake is drawn. */
    fun progressFraction(value: Float?): Float? = value?.takeUnless { it.isNaN() }?.coerceIn(0f, 1f)

    /**
     * Whether options fit a segmented control on a phone: 2–4 options and every label short enough for its share of the row
     * (22 characters for 2 options, 13 for 3, 9 for 4). Otherwise use wrapping chips. Measured in characters, not pixels, so it
     * is a rule of thumb that errs towards chips.
     */
    fun segmentedFits(labels: List<String>): Boolean {
        val limit = when (labels.size) { 2 -> 22; 3 -> 13; 4 -> 9; else -> return false }
        return labels.all { it.length <= limit }
    }

    /**
     * The index of the data point under [x] (px) in a plot that starts at [plotStart] and is [plotWidth] wide, with [count]
     * equal slots — for scrubbing a chart with a finger. Clamped to the first/last point.
     */
    fun scrubIndex(x: Float, plotStart: Float, plotWidth: Float, count: Int): Int {
        require(count > 0) { "count must be > 0" }
        if (plotWidth <= 0f) return 0
        return (((x - plotStart) / plotWidth) * count).toInt().coerceIn(0, count - 1)
    }
}
