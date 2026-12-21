package kmp.bootstrap.appkit.hig

import kotlin.math.abs
import kotlin.math.roundToInt

/*
 * Logic thuần của các control HIG — tách khỏi @Composable để test chạy trên JVM, không cần dựng giao diện.
 */
object HigLogic {
    /** Segment nằm dưới toạ độ [x] (px) trong control rộng [width] có [count] ô bằng nhau. Kẹp vào 0..count-1. */
    fun segmentAt(x: Float, width: Float, count: Int): Int {
        require(count > 0) { "segment count must be > 0" }
        if (width <= 0f) return 0
        return (x / (width / count)).toInt().coerceIn(0, count - 1)
    }

    /** Vị trí (0..count-1, số thực) của con trượt khi đang kéo: ô đang chọn + độ dịch, kẹp hai đầu. */
    fun thumbPosition(selected: Int, dragPx: Float, segmentWidth: Float, count: Int): Float {
        if (segmentWidth <= 0f) return selected.toFloat()
        return (selected + dragPx / segmentWidth).coerceIn(0f, (count - 1).toFloat())
    }

    /** Thả tay: về ô gần nhất. */
    fun settleSegment(position: Float, count: Int): Int = position.roundToInt().coerceIn(0, count - 1)

    /** Bước của stepper (−/+), kẹp vào [min]..[max]. */
    fun step(value: Double, delta: Double, min: Double, max: Double): Double = (value + delta).coerceIn(min, max)

    /** Giá trị slider tại toạ độ [x] trên rãnh rộng [width]; [steps] > 0 thì chốt vào các nấc đều nhau. */
    fun sliderValueAt(x: Float, width: Float, range: ClosedFloatingPointRange<Float>, steps: Int = 0): Float {
        if (width <= 0f) return range.start
        val f = (x / width).coerceIn(0f, 1f)
        val snapped = if (steps > 0) (f * (steps + 1)).roundToInt() / (steps + 1).toFloat() else f
        return range.start + snapped * (range.endInclusive - range.start)
    }

    /** Phân số 0..1 của [value] trong [range]. */
    fun fraction(value: Float, range: ClosedFloatingPointRange<Float>): Float {
        val span = range.endInclusive - range.start
        return if (span == 0f) 0f else ((value - range.start) / span).coerceIn(0f, 1f)
    }

    /**
     * Tiêu đề lớn của thanh điều hướng: 0 = đang hiện đầy đủ, 1 = đã thu vào thanh nhỏ.
     * [scrolledPx] = độ cuộn của nội dung, [collapsePx] = chiều cao vùng tiêu đề lớn.
     */
    fun largeTitleCollapse(scrolledPx: Float, collapsePx: Float): Float =
        if (collapsePx <= 0f) 1f else (scrolledPx / collapsePx).coerceIn(0f, 1f)

    /** Tiêu đề nhỏ ở giữa thanh hiện dần ở nửa sau quá trình thu (giống UIKit). */
    fun inlineTitleAlpha(collapse: Float): Float = ((collapse - 0.5f) * 2f).coerceIn(0f, 1f)

    /** Nơi hàng swipe dừng khi thả tay. */
    enum class SwipeAnchor { Closed, StartOpen, EndOpen, FullStart, FullEnd }

    /**
     * Quyết định khi thả tay ở hàng swipe.
     * [offset] > 0 = kéo sang phải (lộ hành động phía đầu/start). [startWidth]/[endWidth] = bề rộng vùng nút (0 = không có).
     * Kéo quá [fullSwipeFraction] bề rộng hàng → kích hoạt hành động đầu tiên (full swipe), như Mail của iOS.
     * Vận tốc lớn theo một hướng thì mở/đóng theo hướng đó dù chưa quá nửa.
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

    /** Kéo quá mép vùng nút thì chậm dần (cao su), như UIScrollView. */
    fun rubberBand(offset: Float, limit: Float, coefficient: Float = 0.55f): Float {
        val over = abs(offset) - limit
        if (over <= 0f || limit <= 0f) return offset
        val damped = limit + (1f - 1f / (over * coefficient / limit + 1f)) * limit
        return if (offset < 0) -damped else damped
    }

    /** Cột chọn kiểu bánh xe: ô gần tâm nhất theo độ cuộn [scrollPx] và chiều cao mỗi ô [itemPx]. */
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
