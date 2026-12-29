package kmp.bootstrap.appkit.hig

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import kmp.bootstrap.appkit.ThemeMode
import org.jetbrains.skia.Bitmap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Runtime behavior (redraws, sampling, dragging) that screenshots and logic tests cannot see. */
@OptIn(ExperimentalComposeUiApi::class)
class HigBehaviorTest {
    private val frame = 16_000_000L

    /** Idle screen: glass samples the background once and stops (it used to sample 3 times a second, forever). */
    @Test fun glassSamplesBackgroundOnlyWhenItChanges() {
        val scene = ImageComposeScene(400, 400, Density(1f)) {
            HigTheme(ThemeMode.Light) {
                val b = rememberHigBackdrop()
                Box(Modifier.fillMaxSize()) {
                    Box(Modifier.fillMaxSize().higBackdropSource(b).background(Brush.verticalGradient(listOf(Color.Black, Color.White))))
                    GlassSurface(Modifier.align(Alignment.Center).size(200.dp, 60.dp), backdrop = b) {}
                }
            }
        }
        try {
            // ImageComposeScene redraws everything on each render (the background "changes" every frame), so measure while NOT rendering:
            // an idle screen = no drawing = no reason to sample. The old code kept sampling every 300 ms forever.
            var t = 0L
            repeat(10) { scene.render(t); t += frame }
            Thread.sleep(500)                          // let the last sample (after the last draw) finish
            val before = glassSamples
            assertTrue(before > 0, "must sample at least once after drawing")
            Thread.sleep(1_500)
            val idle = glassSamples - before
            assertEquals(0, idle, "sampled $idle times during 1.5 s without drawing")
        } finally { scene.close() }
    }

    /** Drag down to close: the sheet slides out from where it was dragged, without jumping back up first. */
    @Test fun bottomSheetDraggedClosedDoesNotJumpBack() {
        var visible by mutableStateOf(true)
        var dismissed = 0
        val red = Color(0xFFFF0000)
        val scene = ImageComposeScene(400, 1000, Density(1f)) {
            HigTheme(ThemeMode.Light) {
                Box(Modifier.fillMaxSize().background(Color.White))
                HigBottomSheet(visible, { dismissed++; visible = false }) {
                    Box(Modifier.fillMaxWidth().height(400.dp).background(red))
                }
            }
        }
        fun isRed(img: org.jetbrains.skia.Image, y: Int): Boolean {
            val c = Bitmap.makeFromImage(img).getColor(200, y)
            return (c shr 16 and 0xFF) > 200 && (c shr 8 and 0xFF) < 60
        }
        try {
            var t = 0L
            repeat(40) { scene.render(t); t += frame }
            val open = scene.render(t)
            assertTrue(isRed(open, 700), "sheet open: y=700 must be red")
            // Drag from y=700 to y=900 (200px > 1/4 of the sheet height), then release.
            scene.sendPointerEvent(PointerEventType.Press, Offset(200f, 700f))
            for (i in 1..10) { t += frame; scene.render(t); scene.sendPointerEvent(PointerEventType.Move, Offset(200f, 700f + i * 20f)) }
            scene.sendPointerEvent(PointerEventType.Release, Offset(200f, 900f))
            assertEquals(1, dismissed)
            // Next frame: the sheet must still be where it was dragged (red top ~ y=780), not back up (red at y=650).
            t += frame
            val after = scene.render(t)
            assertTrue(!isRed(after, 650), "sheet jumped back up after release")
        } finally { scene.close() }
    }

    /** Open swipe row: tapping the content only closes the row (like iOS) and does not click the content. */
    @Test fun openSwipeRowClosesOnTapWithoutClickingContent() {
        var contentClicks = 0
        var deletes = 0
        val red = Color(0xFFFF0000)
        val scene = ImageComposeScene(400, 100, Density(1f)) {
            HigTheme(ThemeMode.Light) {
                HigSwipeRow(endActions = listOf(HigSwipeAction("Delete", red) { deletes++ }), background = Color.White) {
                    Box(Modifier.fillMaxWidth().height(100.dp).clickable { contentClicks++ })
                }
            }
        }
        fun redAt(x: Int): Boolean { val c = Bitmap.makeFromImage(scene.render(t)).getColor(x, 50); return (c shr 16 and 0xFF) > 200 && (c shr 8 and 0xFF) < 60 }
        try {
            repeat(5) { scene.render(t); t += frame }
            assertTrue(!redAt(390), "no action visible before swiping")
            scene.sendPointerEvent(PointerEventType.Press, Offset(300f, 50f))
            for (i in 1..10) { t += frame; scene.render(t); scene.sendPointerEvent(PointerEventType.Move, Offset(300f - i * 12f, 50f)) }
            scene.sendPointerEvent(PointerEventType.Release, Offset(180f, 50f))
            repeat(40) { t += frame; scene.render(t) }
            assertTrue(redAt(390), "swiping left 120px must reveal Delete")
            scene.sendPointerEvent(PointerEventType.Press, Offset(100f, 50f)); t += frame; scene.render(t)
            scene.sendPointerEvent(PointerEventType.Release, Offset(100f, 50f))
            repeat(40) { t += frame; scene.render(t) }
            assertTrue(!redAt(390), "tapping the content must close the row")
            assertEquals(0, contentClicks, "the closing tap must not click the content")
            assertEquals(0, deletes)
            // Row closed: the next tap reaches the content as usual.
            scene.sendPointerEvent(PointerEventType.Press, Offset(100f, 50f)); t += frame; scene.render(t)
            scene.sendPointerEvent(PointerEventType.Release, Offset(100f, 50f)); t += frame; scene.render(t)
            assertEquals(1, contentClicks)
        } finally { scene.close() }
    }

    private var t = 0L

    /** Dragging across a chart reports the point under the finger, and the press flag goes up and down with the finger. */
    @Test fun chartScrubFollowsTheFinger() {
        val seen = mutableListOf<Int>()
        val presses = mutableListOf<Boolean>()
        val scene = ImageComposeScene(440, 200, Density(1f)) {
            HigTheme(ThemeMode.Light) {
                Box(Modifier.fillMaxSize().chartScrub(10, onIndex = { seen += it }, onPress = { presses += it }, plotStart = 40.dp))
            }
        }
        try {
            scene.render(0)
            scene.sendPointerEvent(PointerEventType.Press, Offset(45f, 100f))
            scene.sendPointerEvent(PointerEventType.Move, Offset(205f, 100f))
            scene.sendPointerEvent(PointerEventType.Move, Offset(435f, 100f))
            scene.sendPointerEvent(PointerEventType.Release, Offset(435f, 100f))
            scene.render(frame)
            assertEquals(listOf(0, 4, 9), seen.distinct(), "points under the finger")
            assertEquals(listOf(true, false), presses)
        } finally { scene.close() }
    }

    /** A screen nested inside HigScaffold can read how much room the floating tab bar takes, without it being passed down. */
    @Test fun scaffoldPaddingReachesNestedContent() {
        var bottom = -1f
        val scene = ImageComposeScene(400, 800, Density(1f)) {
            HigTheme(ThemeMode.Light) {
                HigScaffold(bottomBar = { Box(Modifier.fillMaxWidth().height(70.dp)) }) {
                    Box(Modifier.fillMaxSize()) {
                        Box(Modifier.drawBehind { }) { bottom = LocalHigScaffoldPadding.current.calculateBottomPadding().value }
                    }
                }
            }
        }
        try {
            var t = 0L
            repeat(5) { scene.render(t); t += frame }
            assertEquals(70f, bottom, "nested content must see the tab bar height")
        } finally { scene.close() }
    }
}

