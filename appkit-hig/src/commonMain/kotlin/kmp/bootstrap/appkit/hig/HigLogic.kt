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
}
