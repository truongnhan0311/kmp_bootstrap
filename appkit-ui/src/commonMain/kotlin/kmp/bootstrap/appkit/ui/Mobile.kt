package kmp.bootstrap.appkit.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kmp.bootstrap.appkit.Language
import kmp.bootstrap.appkit.Msg
import kmp.bootstrap.appkit.SvgIcon
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/*
 * For phones (shadcn has none, being web) and layout by screen size:
 *
 *     AdaptiveNav(tabs, selected, onSelect = { selected = it }) {      // phone: bottom tabs · tablet/desktop: side rail
 *         PullToRefresh(refreshing, onRefresh = { reload() }) {
 *             LazyColumn { items(cameras) { cam -> SwipeActions(end = listOf(SwipeAction("Delete", AppIcons.Trash, Tone.Danger) { … })) { CameraRow(cam) } } }
 *         }
 *     }
 */

// ---------- pull to refresh ----------

/** Pull down to refresh. [content] must scroll (LazyColumn, or a Column with verticalScroll). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PullToRefresh(refreshing: Boolean, onRefresh: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    PullToRefreshBox(isRefreshing = refreshing, onRefresh = onRefresh, modifier = modifier.fillMaxSize()) { content() }
}

// ---------- swipe rows ----------

/** A button revealed by swiping a row. */
class SwipeAction(val label: String, val icon: SvgIcon? = null, val tone: Tone = Tone.Neutral, val onClick: () -> Unit)

/** Where a row settles on release: fully open on the side dragged past halfway, otherwise closed. */
fun swipeSnap(offset: Float, startWidth: Float, endWidth: Float): Float = when {
    endWidth > 0 && offset < -endWidth / 2 -> -endWidth
    startWidth > 0 && offset > startWidth / 2 -> startWidth
    else -> 0f
}

/** Swipe a row left to reveal [end] (e.g. Delete), right to reveal [start] (e.g. Pin). Tapping a button runs it and closes the row. */
@Composable
fun SwipeActions(end: List<SwipeAction>, modifier: Modifier = Modifier, start: List<SwipeAction> = emptyList(), actionWidth: Dp = 76.dp, content: @Composable () -> Unit) {
    val px = with(LocalDensity.current) { actionWidth.toPx() }
    val startW = px * start.size
    val endW = px * end.size
    val offset = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    fun close() = scope.launch { offset.animateTo(0f) }
    Box(modifier.fillMaxWidth().clip(RoundedCornerShape(0.dp))) {
        Row(Modifier.matchParentSize()) {
            start.forEach { a -> SwipeButton(a, actionWidth) { close(); a.onClick() } }
            Box(Modifier.weight(1f))
            end.forEach { a -> SwipeButton(a, actionWidth) { close(); a.onClick() } }
        }
        Box(
            Modifier.offset { IntOffset(offset.value.roundToInt(), 0) }.fillMaxWidth().background(A.colors.background)
                .draggable(
                    rememberDraggableState { d -> scope.launch { offset.snapTo((offset.value + d).coerceIn(-endW, startW)) } },
                    Orientation.Horizontal,
                    onDragStopped = { scope.launch { offset.animateTo(swipeSnap(offset.value, startW, endW)) } },
                ),
        ) { content() }
    }
}

@Composable
private fun SwipeButton(a: SwipeAction, width: Dp, onClick: () -> Unit) {
    val bg = if (a.tone == Tone.Neutral) A.colors.muted else toneColor(a.tone)
    val fg = if (a.tone == Tone.Neutral) A.colors.foreground else A.colors.background
    Column(Modifier.width(width).fillMaxHeight().background(bg).clickable(role = Role.Button, onClickLabel = a.label, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        if (a.icon != null) AppIcon(a.icon, size = 20.dp, color = fg)
        Txt(a.label, A.type.tiny.copy(fontWeight = FontWeight.Medium), fg)
    }
}

// ---------- search, floating button ----------

/** A search bar at the top of a screen: magnifier icon, clear button, and "Cancel" when [onCancel] is set and there is text. */
@Composable
fun SearchBar(query: String, onQuery: (String) -> Unit, modifier: Modifier = Modifier, placeholder: String = Language.text(Msg.UiSearch),
              onSubmit: (() -> Unit)? = null, onCancel: (() -> Unit)? = null) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        InputGroup(query, onQuery, Modifier.weight(1f), placeholder = placeholder, icon = AppIcons.Search, clearable = true,
            imeAction = androidx.compose.ui.text.input.ImeAction.Search, onSubmit = onSubmit, label = placeholder)
        if (onCancel != null && query.isNotEmpty()) {
            Txt(Language.text(Msg.UiCancel), A.type.body, A.colors.primary, Modifier.clickable(role = Role.Button) { onQuery(""); onCancel() }.padding(start = 12.dp, top = 8.dp, bottom = 8.dp))
        }
    }
}

/** A floating action button (FAB). With [label] it is an extended button with text. Put it in a `Box` with `Modifier.align(Alignment.BottomEnd).padding(16.dp)`. */
@Composable
fun Fab(icon: SvgIcon, contentLabel: String, onClick: () -> Unit, modifier: Modifier = Modifier, label: String? = null) {
    val c = A.colors
    val shape = RoundedCornerShape(if (label == null) 50 else 18)
    Row(
        modifier.shadow(8.dp, shape).clip(shape).background(c.primary).clickable(role = Role.Button, onClickLabel = contentLabel, onClick = onClick)
            .semantics { contentDescription = contentLabel }
            .padding(horizontal = if (label == null) 16.dp else 20.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(icon, size = 22.dp, color = c.primaryForeground)
        if (label != null) { Box(Modifier.size(8.dp)); Txt(label, A.type.body.copy(fontWeight = FontWeight.SemiBold), c.primaryForeground) }
    }
}

// ---------- steps ----------

/** Numbered steps (camera pairing: 1 Open the app · 2 Scan the code · 3 Done). Steps before [current] show a check. */
@Composable
fun Stepper(steps: List<String>, current: Int, modifier: Modifier = Modifier) {
    val c = A.colors
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        steps.forEachIndexed { i, s ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f).height(2.dp).background(if (i == 0) androidx.compose.ui.graphics.Color.Transparent else if (i <= current) c.primary else c.border))
                    val done = i < current
                    Box(Modifier.size(28.dp).clip(CircleShape).background(if (i <= current) c.primary else c.muted).border(BorderStroke(1.dp, if (i <= current) c.primary else c.border), CircleShape),
                        contentAlignment = Alignment.Center) {
                        if (done) AppIcon(AppIcons.Check, size = 16.dp, color = c.primaryForeground)
                        else Txt("${i + 1}", A.type.small.copy(fontWeight = FontWeight.SemiBold), if (i == current) c.primaryForeground else c.mutedForeground)
                    }
                    Box(Modifier.weight(1f).height(2.dp).background(if (i == steps.lastIndex) androidx.compose.ui.graphics.Color.Transparent else if (i < current) c.primary else c.border))
                }
                Txt(s, A.type.small.copy(textAlign = androidx.compose.ui.text.style.TextAlign.Center), if (i <= current) c.foreground else c.mutedForeground)
            }
        }
    }
}

/** Dots/bars marking the current step (swipeable onboarding). */
@Composable
fun StepDots(count: Int, current: Int, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(count) { i -> Box(Modifier.height(6.dp).width(if (i == current) 18.dp else 6.dp).clip(CircleShape).background(if (i == current) A.colors.primary else A.colors.border)) }
    }
}

// ---------- image viewer ----------

/** Full-screen image viewer: pinch to zoom (up to 5×), double tap to zoom in/out, a close button at the top. */
@Composable
fun ImageViewer(image: ImageBitmap, onClose: () -> Unit, description: String? = null) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        var scale by remember { mutableFloatStateOf(1f) }
        var pan by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
        val state = rememberTransformableState { zoom, move, _ ->
            scale = (scale * zoom).coerceIn(1f, 5f)
            pan = if (scale == 1f) androidx.compose.ui.geometry.Offset.Zero else pan + move
        }
        Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black)) {
            Image(image, description, contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().transformable(state)
                    .pointerInputDoubleTap { if (scale > 1f) { scale = 1f; pan = androidx.compose.ui.geometry.Offset.Zero } else scale = 2.5f }
                    .graphicsLayer { scaleX = scale; scaleY = scale; translationX = pan.x; translationY = pan.y })
            Box(Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(12.dp)) {
                AppIconButton(AppIcons.X, Language.text(Msg.UiClose), onClose, variant = ButtonVariant.Secondary)
            }
        }
    }
}

private fun Modifier.pointerInputDoubleTap(onDoubleTap: () -> Unit) =
    pointerInput(Unit) { detectTapGestures(onDoubleTap = { onDoubleTap() }) }

// ---------- layout by screen size ----------

/** Window size by width (Material breakpoints: < 600dp phones, < 840dp portrait tablets / foldables, otherwise wide). */
enum class WindowWidth { Compact, Medium, Expanded }

fun windowWidthOf(width: Dp): WindowWidth = when {
    width < 600.dp -> WindowWidth.Compact
    width < 840.dp -> WindowWidth.Medium
    else -> WindowWidth.Expanded
}

/** Picks a layout by the available space (like responsive CSS): without [medium], [expanded] is used. Measured on the parent, not the whole screen. */
@Composable
fun Adaptive(modifier: Modifier = Modifier, compact: @Composable () -> Unit, medium: (@Composable () -> Unit)? = null, expanded: @Composable () -> Unit) {
    BoxWithConstraints(modifier) {
        when (windowWidthOf(maxWidth)) {
            WindowWidth.Compact -> compact()
            WindowWidth.Medium -> (medium ?: expanded)()
            WindowWidth.Expanded -> expanded()
        }
    }
}

/** Two panes (list | detail) with a draggable divider. On phones use it with [Adaptive] to show one pane only. */
@Composable
fun TwoPane(first: @Composable () -> Unit, second: @Composable () -> Unit, modifier: Modifier = Modifier, ratio: Float = 0.4f, resizable: Boolean = true) {
    var r by remember { mutableFloatStateOf(ratio) }
    BoxWithConstraints(modifier.fillMaxSize()) {
        val total = with(LocalDensity.current) { maxWidth.toPx() }
        Row(Modifier.fillMaxSize()) {
            Box(Modifier.weight(r).fillMaxHeight()) { first() }
            Box(
                Modifier.width(9.dp).fillMaxHeight().then(if (resizable) Modifier.draggable(rememberDraggableState { d -> r = (r + d / total).coerceIn(0.2f, 0.8f) }, Orientation.Horizontal) else Modifier),
                contentAlignment = Alignment.Center,
            ) { Box(Modifier.width(1.dp).fillMaxHeight().background(A.colors.border)); if (resizable) Box(Modifier.size(width = 5.dp, height = 32.dp).clip(CircleShape).background(A.colors.border)) }
            Box(Modifier.weight(1f - r).fillMaxHeight()) { second() }
        }
    }
}

/** A side navigation rail (collapsed shadcn Sidebar) for tablets/desktop: icon + text stacked. */
@Composable
fun <T> NavRail(items: List<TabItem<T>>, selected: T, modifier: Modifier = Modifier, header: (@Composable () -> Unit)? = null, onSelect: (T) -> Unit) {
    val c = A.colors
    Column(modifier.fillMaxHeight().width(88.dp).background(c.card).padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        header?.invoke()
        items.forEach { t ->
            val active = t.key == selected
            Column(Modifier.width(72.dp).clip(RoundedCornerShape(12.dp)).background(if (active) c.muted else androidx.compose.ui.graphics.Color.Transparent)
                .clickable(role = Role.Tab, onClickLabel = t.label) { onSelect(t.key) }.padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (t.icon != null) AppIcon(t.icon, size = 22.dp, color = if (active) c.primary else c.mutedForeground)
                Txt(t.label, A.type.tiny.copy(fontSize = 11.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal), if (active) c.foreground else c.mutedForeground, maxLines = 1)
            }
        }
    }
}

/** Navigation that adapts to the screen: phones → bottom [TabBar]; tablets/desktop → [NavRail] on the left. */
@Composable
fun <T> AdaptiveNav(items: List<TabItem<T>>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Adaptive(modifier.fillMaxSize(),
        compact = { Column(Modifier.fillMaxSize().bgBackground()) { Box(Modifier.weight(1f).fillMaxWidth()) { content() }; TabBar(items, selected, onSelect = onSelect) } },
        expanded = { Row(Modifier.fillMaxSize().bgBackground()) { NavRail(items, selected, onSelect = onSelect); Box(Modifier.width(1.dp).fillMaxHeight().background(A.colors.border)); Box(Modifier.weight(1f).fillMaxHeight()) { content() } } },
    )
}
