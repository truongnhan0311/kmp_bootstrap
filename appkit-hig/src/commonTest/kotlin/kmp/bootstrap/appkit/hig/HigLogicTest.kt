package kmp.bootstrap.appkit.hig

import androidx.compose.ui.graphics.Color
import kmp.bootstrap.appkit.hig.HigLogic.SwipeAnchor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class HigLogicTest {
    @Test fun segmentAtSplitsEvenlyAndClamps() {
        assertEquals(0, HigLogic.segmentAt(0f, 300f, 3))
        assertEquals(1, HigLogic.segmentAt(150f, 300f, 3))
        assertEquals(2, HigLogic.segmentAt(299f, 300f, 3))
        assertEquals(2, HigLogic.segmentAt(500f, 300f, 3))   // past the right edge
        assertEquals(0, HigLogic.segmentAt(-20f, 300f, 3))   // past the left edge
        assertEquals(0, HigLogic.segmentAt(10f, 0f, 3))      // not measured yet
        assertFailsWith<IllegalArgumentException> { HigLogic.segmentAt(0f, 100f, 0) }
    }

    @Test fun thumbDragClampsAndSettlesToNearest() {
        assertEquals(1.5f, HigLogic.thumbPosition(1, 50f, 100f, 3))
        assertEquals(2f, HigLogic.thumbPosition(1, 900f, 100f, 3))
        assertEquals(0f, HigLogic.thumbPosition(0, -40f, 100f, 3))
        assertEquals(2, HigLogic.settleSegment(1.6f, 3))
        assertEquals(1, HigLogic.settleSegment(1.4f, 3))
    }

    @Test fun stepperAndSliderClamp() {
        assertEquals(10.0, HigLogic.step(9.5, 1.0, 0.0, 10.0))
        assertEquals(0.0, HigLogic.step(0.0, -1.0, 0.0, 10.0))
        assertEquals(50f, HigLogic.sliderValueAt(100f, 200f, 0f..100f))
        assertEquals(100f, HigLogic.sliderValueAt(400f, 200f, 0f..100f))
        assertEquals(0f, HigLogic.sliderValueAt(-5f, 200f, 0f..100f))
        // 3 stops in between → 0, 25, 50, 75, 100
        assertEquals(25f, HigLogic.sliderValueAt(60f, 200f, 0f..100f, steps = 3))
        assertEquals(0.25f, HigLogic.fraction(25f, 0f..100f))
        assertEquals(0f, HigLogic.fraction(5f, 5f..5f))
    }

    @Test fun largeTitleCollapsesAndInlineTitleFadesInSecondHalf() {
        assertEquals(0f, HigLogic.largeTitleCollapse(0f, 100f))
        assertEquals(0.5f, HigLogic.largeTitleCollapse(50f, 100f))
        assertEquals(1f, HigLogic.largeTitleCollapse(400f, 100f))
        assertEquals(0f, HigLogic.inlineTitleAlpha(0.5f))
        assertEquals(1f, HigLogic.inlineTitleAlpha(1f))
        assertEquals(0.5f, HigLogic.inlineTitleAlpha(0.75f))
    }

    @Test fun swipeSettles() {
        val w = 400f
        assertEquals(SwipeAnchor.Closed, HigLogic.settleSwipe(30f, 0f, w, 150f, 150f))
        assertEquals(SwipeAnchor.StartOpen, HigLogic.settleSwipe(90f, 0f, w, 150f, 150f))
        assertEquals(SwipeAnchor.EndOpen, HigLogic.settleSwipe(-90f, 0f, w, 150f, 150f))
        assertEquals(SwipeAnchor.EndOpen, HigLogic.settleSwipe(-20f, -2000f, w, 150f, 150f))   // fast fling
        assertEquals(SwipeAnchor.Closed, HigLogic.settleSwipe(120f, -2000f, w, 150f, 150f))    // fast fling the other way
        assertEquals(SwipeAnchor.FullEnd, HigLogic.settleSwipe(-300f, 0f, w, 150f, 150f))
        assertEquals(SwipeAnchor.EndOpen, HigLogic.settleSwipe(-300f, 0f, w, 150f, 150f, allowFullSwipe = false))
        assertEquals(SwipeAnchor.Closed, HigLogic.settleSwipe(200f, 0f, w, 0f, 150f))          // no actions on that side
    }

    @Test fun rubberBandSlowsPastLimitButKeepsSign() {
        assertEquals(50f, HigLogic.rubberBand(50f, 100f))
        val over = HigLogic.rubberBand(300f, 100f)
        assertTrue(over in 100f..200f, "$over")
        assertEquals(-over, HigLogic.rubberBand(-300f, 100f))
    }

    @Test fun wheelIndex() {
        assertEquals(2, HigLogic.wheelIndex(70f, 32f, 10))
        assertEquals(9, HigLogic.wheelIndex(9999f, 32f, 10))
        assertEquals(0, HigLogic.wheelIndex(10f, 32f, 0))
    }
}

class HigColorsTest {
    @Test fun systemColorsMatchApplePalette() {
        assertEquals(Color(0, 136, 255), SystemColors.blue.resolve(dark = false))
        assertEquals(Color(0, 145, 255), SystemColors.blue.resolve(dark = true))
        assertEquals(Color(30, 110, 244), SystemColors.blue.resolve(dark = false, highContrast = true))
        assertEquals(13, SystemColors.all.size)
    }

    @Test fun accentDefaultsToSystemBlueAndCanComeFromApp() {
        assertEquals(SystemColors.blue.light, higColors(dark = false).accent)
        val brand = Color(0xFF7C3AED)
        val c = higColors(dark = true, accent = brand)
        assertEquals(brand, c.accent)
        assertEquals(Color.White, c.onAccent)
    }

    @Test fun labelsReadableOnTheirBackgrounds() {
        for (dark in listOf(false, true)) {
            val c = higColors(dark)
            for (bg in listOf(c.background, c.groupedBackground, c.secondaryGroupedBackground)) {
                assertTrue(contrastRatio(c.label, bg) >= 15.0, "label dark=$dark")
                // Apple's secondaryLabel ~ AA for large text (≥ 3:1); with increased contrast it reaches AA for body text (≥ 4.5:1)
                assertTrue(contrastRatio(c.secondaryLabel.over(bg), bg) >= 3.0, "secondary dark=$dark")
                val hc = higColors(dark, highContrast = true)
                assertTrue(contrastRatio(hc.secondaryLabel.over(bg), bg) >= 4.5, "secondary HC dark=$dark ${contrastRatio(hc.secondaryLabel.over(bg), bg)}")
            }
        }
    }

    @Test fun contrastMathMatchesWcag() {
        assertEquals(21.0, contrastRatio(Color.Black, Color.White), 0.01)
        assertEquals(1.0, contrastRatio(Color.Red, Color.Red), 0.0001)
        assertEquals(Color.Black, readableOn(Color(0xFFFFCC00)))   // yellow → black text
        assertEquals(Color.White, readableOn(Color(0xFF1C1C1E)))
    }
}

class GlassLogicTest {
    @Test fun contentColorFollowsBackdropWithHysteresis() {
        assertEquals(Color.Black, glassContentColor(0.9))
        assertEquals(Color.White, glassContentColor(0.1))
        // 0.52 is inside the hysteresis band: keep the previous color so it does not flicker
        assertEquals(Color.White, glassContentColor(0.52, previousIsDark = false))
        assertEquals(Color.Black, glassContentColor(0.48, previousIsDark = true))
    }

    @Test fun averageLuminanceBlendsTransparentPixelsOverFallback() {
        val white = 0xFFFFFFFF.toInt(); val black = 0xFF000000.toInt(); val clear = 0x00000000
        assertEquals(0.5, averageLuminance(intArrayOf(white, black), Color.White), 0.001)
        assertEquals(1.0, averageLuminance(intArrayOf(clear), Color.White), 0.001)
        assertEquals(1.0, averageLuminance(intArrayOf(), Color.White), 0.001)
    }

    @Test fun reduceTransparencyMakesGlassOpaque() {
        assertEquals(1f, glassTint(dark = false, hasBackdrop = true, reduceTransparency = true).alpha)
        assertTrue(glassTint(dark = false, hasBackdrop = true, reduceTransparency = false).alpha < 0.5f)
        assertTrue(glassTint(dark = true, hasBackdrop = false, reduceTransparency = false).alpha > 0.8f)
    }
}

class AdaptiveTest {
    @Test fun autoPicksHigOnAppleOnly() {
        assertEquals(DesignSystem.Hig, resolveDesignSystem(DesignSystem.Auto, apple = true))
        assertEquals(DesignSystem.Material, resolveDesignSystem(DesignSystem.Auto, apple = false))
        assertEquals(DesignSystem.Hig, resolveDesignSystem(DesignSystem.Hig, apple = false))
        assertEquals(DesignSystem.Material, resolveDesignSystem(DesignSystem.Material, apple = true))
        assertEquals(false, isApplePlatform)   // tests run on the JVM desktop
    }

    @Test fun sheetDismissesPastAQuarterOrOnFastFling() {
        assertTrue(HigLogic.sheetShouldDismiss(101f, 0f, 400f, 800f))
        assertFalse(HigLogic.sheetShouldDismiss(99f, 0f, 400f, 800f))
        assertTrue(HigLogic.sheetShouldDismiss(10f, 900f, 400f, 800f))
    }

    @Test fun materialAlertKeepsEveryButtonAndNeverShowsCancelTwice() {
        val cancel = "Cancel"
        assertEquals(listOf(cancel) to null, HigLogic.materialAlertButtons(listOf(cancel)) { it == cancel })
        assertEquals(listOf("Delete") to cancel, HigLogic.materialAlertButtons(listOf(cancel, "Delete")) { it == cancel })
        assertEquals(listOf("A", "B", "C") to cancel, HigLogic.materialAlertButtons(listOf("A", cancel, "B", "C")) { it == cancel })
        assertEquals(listOf("A", "B") to null, HigLogic.materialAlertButtons(listOf("A", "B")) { it == cancel })
    }

    @Test fun daysInMonthKnowsLeapYears() {
        assertEquals(31, HigLogic.daysInMonth(2026, 12))
        assertEquals(30, HigLogic.daysInMonth(2026, 11))
        assertEquals(28, HigLogic.daysInMonth(2026, 2))
        assertEquals(29, HigLogic.daysInMonth(2028, 2))
        assertEquals(28, HigLogic.daysInMonth(2100, 2))   // divisible by 100, not by 400
        assertEquals(29, HigLogic.daysInMonth(2000, 2))   // divisible by 400
        assertFailsWith<IllegalArgumentException> { HigLogic.daysInMonth(2026, 13) }
    }

    @Test fun isoDayOfWeekMatchesKnownDates() {
        assertEquals(2, HigLogic.isoDayOfWeek(2026, 12, 29))  // Tuesday
        assertEquals(1, HigLogic.isoDayOfWeek(2026, 12, 28))  // Monday
        assertEquals(7, HigLogic.isoDayOfWeek(2027, 1, 3))    // Sunday
        assertEquals(6, HigLogic.isoDayOfWeek(2000, 1, 1))    // Saturday
        assertEquals(4, HigLogic.isoDayOfWeek(2024, 2, 29))   // Thursday, leap day
    }

    @Test fun monthGridPadsToWholeWeeks() {
        // December 2026 starts on a Tuesday: one blank before it when weeks start on Monday.
        val dec = HigLogic.monthGrid(2026, 12)
        assertEquals(listOf(null, 1, 2, 3, 4, 5, 6), dec.take(7))
        assertEquals(0, dec.size % 7)
        assertEquals((1..31).toList(), dec.filterNotNull())
        // Weeks starting on Sunday: two blanks before Tuesday the 1st.
        assertEquals(listOf(null, null, 1), HigLogic.monthGrid(2026, 12, firstDayOfWeek = 7).take(3))
        // February 2027 starts on a Monday and has 28 days: exactly four weeks, no padding.
        assertEquals((1..28).toList(), HigLogic.monthGrid(2027, 2))
        assertFailsWith<IllegalArgumentException> { HigLogic.monthGrid(2026, 12, firstDayOfWeek = 0) }
    }

    @Test fun shiftMonthCrossesYears() {
        assertEquals(2027 to 1, HigLogic.shiftMonth(2026, 12, 1))
        assertEquals(2025 to 12, HigLogic.shiftMonth(2026, 1, -1))
        assertEquals(2026 to 6, HigLogic.shiftMonth(2026, 6, 0))
        assertEquals(2024 to 11, HigLogic.shiftMonth(2026, 1, -14))
    }

    @Test fun monotoneTangentsNeverOvershoot() {
        val xs = floatArrayOf(0f, 1f, 2f, 3f, 4f, 5f)
        val ys = floatArrayOf(10f, 10f, 30f, 31f, 5f, 5f)
        val m = HigLogic.monotoneTangents(xs, ys)
        // Flat runs stay flat; the peak (index 3) and the floor have zero slope, so the curve does not rise above 31 or dip below 5.
        assertEquals(0f, m[0]); assertEquals(0f, m[1]); assertEquals(0f, m[3]); assertEquals(0f, m[4]); assertEquals(0f, m[5])
        // Each Bezier control point (y ± m·dx/3) stays inside its segment's value range.
        for (k in 0 until xs.size - 1) {
            val dx = xs[k + 1] - xs[k]
            // 0.01 of slack: at the limit the control point lands exactly on the neighbor's value, give or take float rounding.
            val lo = minOf(ys[k], ys[k + 1]) - 0.01f; val hi = maxOf(ys[k], ys[k + 1]) + 0.01f
            assertTrue(ys[k] + m[k] * dx / 3 in lo..hi, "control 1 of segment $k leaves the data range")
            assertTrue(ys[k + 1] - m[k + 1] * dx / 3 in lo..hi, "control 2 of segment $k leaves the data range")
        }
    }

    @Test fun monotoneTangentsHandleShortAndBadInput() {
        assertEquals(0, HigLogic.monotoneTangents(floatArrayOf(), floatArrayOf()).size)
        assertEquals(0f, HigLogic.monotoneTangents(floatArrayOf(1f), floatArrayOf(4f))[0])
        assertEquals(2f, HigLogic.monotoneTangents(floatArrayOf(0f, 1f), floatArrayOf(0f, 2f))[0])
        assertFailsWith<IllegalArgumentException> { HigLogic.monotoneTangents(floatArrayOf(0f, 0f), floatArrayOf(1f, 2f)) }
        assertFailsWith<IllegalArgumentException> { HigLogic.monotoneTangents(floatArrayOf(0f), floatArrayOf(1f, 2f)) }
    }

    @Test fun progressFractionClampsAndKeepsUnknown() {
        assertEquals(0.4f, HigLogic.progressFraction(0.4f))
        assertEquals(1f, HigLogic.progressFraction(1.7f))
        assertEquals(0f, HigLogic.progressFraction(-0.2f))
        assertEquals(null, HigLogic.progressFraction(null))       // unknown: draw the track only, never a fake 0
        assertEquals(null, HigLogic.progressFraction(Float.NaN))
    }

    @Test fun segmentedFitsOnlyFewShortLabels() {
        assertTrue(HigLogic.segmentedFits(listOf("Following", "Explore")))
        assertTrue(HigLogic.segmentedFits(listOf("6 weeks", "3 months", "6 months")))
        assertFalse(HigLogic.segmentedFits(listOf("Day")))                                  // one option is not a choice
        assertFalse(HigLogic.segmentedFits(listOf("A", "B", "C", "D", "E")))                // five: use chips
        assertFalse(HigLogic.segmentedFits(listOf("Overview", "Charts", "Efforts", "Statistics")))   // 4 labels, one over 9 chars
        assertTrue(HigLogic.segmentedFits(listOf("All", "Up", "Flat", "Down")))
    }

    @Test fun scrubIndexMapsTheFingerToAPoint() {
        // A plot from x=40 to x=440 (400 px) with 10 points: 40 px per point.
        assertEquals(0, HigLogic.scrubIndex(40f, 40f, 400f, 10))
        assertEquals(0, HigLogic.scrubIndex(79f, 40f, 400f, 10))
        assertEquals(1, HigLogic.scrubIndex(80f, 40f, 400f, 10))
        assertEquals(9, HigLogic.scrubIndex(439f, 40f, 400f, 10))
        assertEquals(0, HigLogic.scrubIndex(5f, 40f, 400f, 10))      // left of the plot: first point
        assertEquals(9, HigLogic.scrubIndex(600f, 40f, 400f, 10))    // right of the plot: last point
        assertEquals(0, HigLogic.scrubIndex(100f, 40f, 0f, 10))      // not measured yet
        assertFailsWith<IllegalArgumentException> { HigLogic.scrubIndex(0f, 0f, 100f, 0) }
    }
}
