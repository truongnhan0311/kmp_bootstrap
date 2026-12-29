package kmp.bootstrap.appkit.hig

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** A Popup is a separate window, so there is no backdrop to blur → the near-opaque material iOS uses when blur is unavailable. */
@Composable
private fun dialogMaterial(): Color = if (H.colors.dark) Color(0xFF2C2C2E).copy(alpha = 0.97f) else Color(0xFFF9F9FB).copy(alpha = 0.97f)

enum class HigActionRole { Default, Preferred, Cancel, Destructive }

/** One button of an alert/action sheet. Text comes from the app's Language/Msg (the kit holds no visible text). */
data class HigDialogAction(val label: String, val role: HigActionRole = HigActionRole.Default, val onClick: () -> Unit)

/**
 * The shared overlay: a full-screen Popup with a light scrim, kept until the closing animation ends.
 * Tapping outside → [onDismiss] (if [dismissOnScrim]).
 */
@Composable
internal fun HigOverlay(
    visible: Boolean, onDismiss: () -> Unit, dismissOnScrim: Boolean, alignment: Alignment,
    enter: androidx.compose.animation.EnterTransition, exit: androidx.compose.animation.ExitTransition,
    content: @Composable BoxScope.() -> Unit,
) {
    val state = remember { MutableTransitionState(false) }
    state.targetState = visible
    if (!state.currentState && !state.targetState && state.isIdle) return
    Popup(alignment = Alignment.Center, onDismissRequest = onDismiss, properties = PopupProperties(focusable = true)) {
        Box(Modifier.fillMaxSize()) {
            AnimatedVisibility(state, enter = fadeIn(tween(200)), exit = fadeOut(tween(160))) {
                Box(
                    Modifier.fillMaxSize().background(Color.Black.copy(alpha = if (H.colors.dark) 0.48f else 0.2f))
                        .clickable(remember { MutableInteractionSource() }, null, enabled = dismissOnScrim, onClick = onDismiss)
                )
            }
            AnimatedVisibility(state, Modifier.align(alignment), enter = enter, exit = exit) { Box(content = content) }
        }
    }
}

/**
 * The iOS 26 alert: a 300dp glass card with 34dp corners, a bold title + message, capsule buttons. 2 buttons → side by side; otherwise stacked.
 * [HigActionRole.Preferred] is accent filled; Destructive has red text; Cancel is always last (stacked) or on the left (side by side).
 */
@Composable
fun HigAlertDialog(
    visible: Boolean, onDismissRequest: () -> Unit, title: String, message: String? = null,
    actions: List<HigDialogAction>, content: (@Composable ColumnScope.() -> Unit)? = null,
) {
    require(actions.isNotEmpty()) { "HigAlertDialog needs at least one action" }
    HigOverlay(
        visible, onDismissRequest, dismissOnScrim = false, alignment = Alignment.Center,
        enter = scaleIn(initialScale = 0.94f, animationSpec = spring(dampingRatio = 0.8f)) + fadeIn(tween(180)),
        exit = scaleOut(targetScale = 0.98f, animationSpec = tween(120)) + fadeOut(tween(120)),
    ) {
        GlassSurface(Modifier.widthIn(max = 300.dp).padding(horizontal = 14.dp), shape = HigShapes.dialog, backdrop = null, tint = dialogMaterial(), adaptiveContent = false, contentColor = H.colors.label) {
            Column(Modifier.padding(start = 22.dp, end = 22.dp, top = 22.dp, bottom = 16.dp)) {
                HigText(title, Modifier.fillMaxWidth(), style = H.type.headline, color = H.colors.label, textAlign = TextAlign.Center)
                if (message != null) {
                    HigText(message, Modifier.fillMaxWidth().padding(top = 10.dp), style = H.type.subheadline, color = H.colors.label, textAlign = TextAlign.Center)
                }
                content?.let { Column(Modifier.padding(top = 12.dp), content = it) }
                val ordered = actions.sortedBy { if (it.role == HigActionRole.Cancel) 1 else 0 }
                if (ordered.size == 2) {
                    val pair = ordered.sortedBy { if (it.role == HigActionRole.Cancel) 0 else 1 }
                    Row(Modifier.fillMaxWidth().padding(top = 22.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        pair.forEach { DialogButton(it, onDismissRequest, Modifier.weight(1f)) }
                    }
                } else {
                    Column(Modifier.fillMaxWidth().padding(top = 22.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ordered.forEach { DialogButton(it, onDismissRequest, Modifier.fillMaxWidth()) }
                    }
                }
            }
        }
    }
}

@Composable
private fun DialogButton(a: HigDialogAction, dismiss: () -> Unit, modifier: Modifier) {
    val c = H.colors
    val (bg, fg) = when (a.role) {
        HigActionRole.Preferred -> c.accent to readableOn(c.accent)
        HigActionRole.Destructive -> c.fill to c.destructive
        else -> c.fill to c.label
    }
    Box(
        modifier.height(48.dp).clip(HigShapes.capsule).background(bg)
            .clickable(role = Role.Button) { a.onClick(); dismiss() },
        contentAlignment = Alignment.Center,
    ) {
        HigText(a.label, style = H.type.body.copy(fontWeight = if (a.role == HigActionRole.Cancel) FontWeight.Normal else FontWeight.SemiBold), color = fg, maxLines = 1)
    }
}

/**
 * The iOS 26 action sheet: a floating glass panel at the bottom, a list of choices + a separate Cancel button.
 * The action with the Cancel role becomes the bottom button.
 */
@Composable
fun HigActionSheet(
    visible: Boolean, onDismissRequest: () -> Unit, actions: List<HigDialogAction>,
    title: String? = null, message: String? = null,
) {
    val cancel = actions.firstOrNull { it.role == HigActionRole.Cancel }
    val others = actions.filter { it.role != HigActionRole.Cancel }
    HigOverlay(
        visible, onDismissRequest, dismissOnScrim = true, alignment = Alignment.BottomCenter,
        enter = slideInVertically(spring(dampingRatio = 0.86f)) { it }, exit = slideOutVertically(tween(180)) { it },
    ) {
        Column(
            Modifier.widthIn(max = 500.dp).fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            GlassSurface(Modifier.fillMaxWidth(), shape = HigShapes.dialog, backdrop = null, tint = dialogMaterial(), adaptiveContent = false, contentColor = H.colors.label) {
                Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                    if (title != null || message != null) {
                        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            if (title != null) HigText(title, style = H.type.footnote.copy(fontWeight = FontWeight.SemiBold), color = H.colors.secondaryLabel, textAlign = TextAlign.Center)
                            if (message != null) HigText(message, style = H.type.footnote, color = H.colors.secondaryLabel, textAlign = TextAlign.Center)
                        }
                    }
                    others.forEach { a -> SheetRow(a, onDismissRequest) }
                }
            }
            if (cancel != null) {
                GlassSurface(Modifier.fillMaxWidth(), shape = HigShapes.capsule, backdrop = null, tint = dialogMaterial(), adaptiveContent = false, contentColor = H.colors.label) {
                    SheetRow(cancel, onDismissRequest, bold = true)
                }
            }
        }
    }
}

@Composable
private fun SheetRow(a: HigDialogAction, dismiss: () -> Unit, bold: Boolean = false) {
    val c = H.colors
    Box(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(role = Role.Button) { a.onClick(); dismiss() },
        contentAlignment = Alignment.Center,
    ) {
        HigText(
            a.label, style = H.type.body.copy(fontWeight = if (bold || a.role == HigActionRole.Preferred) FontWeight.SemiBold else FontWeight.Normal),
            color = if (a.role == HigActionRole.Destructive) c.destructive else c.accent, maxLines = 1,
        )
    }
}

/**
 * The iOS 26 bottom sheet: a 38dp-rounded panel with a grabber; drag down past 1/4 of its height (or fling) to close.
 */
@Composable
fun HigBottomSheet(
    visible: Boolean, onDismissRequest: () -> Unit, modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scope = rememberCoroutineScope()
    val drag = remember { Animatable(0f) }
    val density = LocalDensity.current
    val stillVisible by rememberUpdatedState(visible)
    // Drag to close: KEEP the dragged offset so the sheet slides out from there (resetting it here made it jump up first).
    // Reset when shown again; if the app ignores onDismissRequest, the sheet springs back by itself.
    LaunchedEffect(visible) { if (visible) drag.snapTo(0f) }
    HigOverlay(
        visible, onDismissRequest, dismissOnScrim = true, alignment = Alignment.BottomCenter,
        enter = slideInVertically(spring(dampingRatio = 0.9f, stiffness = 400f)) { it }, exit = slideOutVertically(tween(220)) { it },
    ) {
        val heightPx = remember { floatArrayOf(1f) }
        Column(
            modifier.fillMaxWidth()
                .offset { IntOffset(0, drag.value.roundToInt()) }
                .onSizeChanged { heightPx[0] = it.height.toFloat() }
                .clip(HigShapes.sheet)
                .background(H.colors.secondaryGroupedBackground)
                .draggable(
                    rememberDraggableState { d -> scope.launch { drag.snapTo((drag.value + d).coerceAtLeast(0f)) } },
                    Orientation.Vertical,
                    onDragStopped = { v ->
                        if (HigLogic.sheetShouldDismiss(drag.value, v, heightPx[0], with(density) { 800.dp.toPx() })) {
                            onDismissRequest()
                            delay(400)
                            if (stillVisible) drag.animateTo(0f, spring(dampingRatio = 0.8f))
                        } else drag.animateTo(0f, spring(dampingRatio = 0.8f))
                    },
                )
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.padding(top = 6.dp, bottom = 8.dp).size(36.dp, 5.dp).clip(HigShapes.capsule).background(H.colors.tertiaryLabel))
            Column(Modifier.fillMaxWidth(), content = content)
        }
    }
}

/**
 * The common confirmation: a question, a cancel button and one confirm button (red when [destructive]). Shortcut for
 * [HigAlertDialog] with two actions; the dialog closes itself after either button.
 */
@Composable
fun HigConfirmDialog(
    visible: Boolean, title: String, confirmLabel: String, cancelLabel: String, onConfirm: () -> Unit, onDismissRequest: () -> Unit,
    message: String? = null, destructive: Boolean = true,
) = HigAlertDialog(
    visible = visible, onDismissRequest = onDismissRequest, title = title, message = message,
    actions = listOf(
        HigDialogAction(cancelLabel, HigActionRole.Cancel) {},
        HigDialogAction(confirmLabel, if (destructive) HigActionRole.Destructive else HigActionRole.Preferred, onConfirm),
    ),
)
