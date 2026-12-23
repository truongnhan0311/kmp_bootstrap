package kmp.bootstrap.appkit.hig

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.progressSemantics
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kmp.bootstrap.appkit.SvgIcon
import kmp.bootstrap.appkit.ui.AppIcon
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** HIG text; the default color = the current content color (follows buttons/glass). */
@Composable
fun HigText(
    text: String, modifier: Modifier = Modifier, style: TextStyle = H.type.body, color: Color = LocalHigContentColor.current,
    maxLines: Int = Int.MAX_VALUE, textAlign: TextAlign? = null,
) = Text(text, modifier, color = color, style = style, maxLines = maxLines, overflow = TextOverflow.Ellipsis, textAlign = textAlign)

/** An SVG icon (appkit-ui `AppIcons` or the app's SVG) in the current content color. */
@Composable
fun HigIcon(icon: SvgIcon, modifier: Modifier = Modifier, size: Dp = 20.dp, color: Color = LocalHigContentColor.current) =
    AppIcon(icon, modifier, size, color)

// ───────────────────────────── Button ─────────────────────────────

/** iOS 26 button styles: Filled (prominent), Tinted, Gray, Plain (text only), Glass, ProminentGlass (accent-tinted glass). */
enum class HigButtonStyle { Filled, Tinted, Gray, Plain, Glass, ProminentGlass }

enum class HigButtonSize(val height: Dp, val padding: PaddingValues) {
    Small(28.dp, PaddingValues(horizontal = 12.dp)),
    Medium(34.dp, PaddingValues(horizontal = 14.dp)),
    Large(50.dp, PaddingValues(horizontal = 20.dp)),
}

/**
 * A HIG button. Pressed: Plain fades, filled buttons darken, glass buttons swell (iOS 26) with a spring.
 * [destructive] → the system red instead of the accent.
 */
@Composable
fun HigButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: HigButtonStyle = HigButtonStyle.Filled,
    size: HigButtonSize = HigButtonSize.Medium,
    enabled: Boolean = true,
    destructive: Boolean = false,
    fullWidth: Boolean = false,
    content: @Composable RowScope.() -> Unit,
) {
    val c = H.colors
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val accent = if (destructive) c.destructive else c.accent
    val glass = style == HigButtonStyle.Glass || style == HigButtonStyle.ProminentGlass
    val reduceMotion = H.a11y.reduceMotion
    val scale by animateFloatAsState(
        if (pressed && glass && !reduceMotion) 1.06f else 1f,
        spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow),
    )
    val pressAlpha by animateFloatAsState(if (pressed && style == HigButtonStyle.Plain) 0.35f else 1f, tween(if (pressed) 0 else 220))
    val (bg, fg) = when (style) {
        HigButtonStyle.Filled -> accent to readableOn(accent)
        HigButtonStyle.Tinted -> accent.copy(alpha = if (c.dark) 0.24f else 0.15f) to accent
        HigButtonStyle.Gray -> c.tertiaryFill to accent
        HigButtonStyle.Plain -> Color.Transparent to accent
        HigButtonStyle.Glass -> Color.Transparent to (if (destructive) c.destructive else Color.Unspecified)
        HigButtonStyle.ProminentGlass -> Color.Transparent to readableOn(accent)
    }
    val shape = HigShapes.capsule
    val base = modifier
        .then(if (fullWidth) Modifier.fillMaxWidth() else Modifier)
        .heightIn(min = maxOf(size.height, HigMetrics.minTouch))
        .alpha(if (enabled) pressAlpha else 0.4f)
        .scale(scale)
    val rowContent: @Composable () -> Unit = {
        Row(
            Modifier.then(if (fullWidth) Modifier.fillMaxWidth() else Modifier).height(size.height).padding(size.padding),
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
    val textStyle = if (size == HigButtonSize.Large) H.type.headline else H.type.subheadline.copy(fontWeight = FontWeight.SemiBold)
    val click = Modifier.clickable(interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
    Box(base, contentAlignment = Alignment.Center) {
        if (glass) {
            GlassSurface(
                modifier = click,
                shape = shape,
                tint = if (style == HigButtonStyle.ProminentGlass) accent.copy(alpha = 0.88f) else Color.Unspecified,
                contentColor = fg,
            ) { CompositionLocalProvider(androidx.compose.material3.LocalTextStyle provides textStyle) { rowContent() } }
        } else {
            val pressedOverlay = if (pressed && style != HigButtonStyle.Plain) (if (c.dark) Color.White else Color.Black).copy(alpha = 0.12f) else Color.Transparent
            Box(Modifier.clip(shape).background(bg).background(pressedOverlay).then(click), contentAlignment = Alignment.Center) {
                CompositionLocalProvider(LocalHigContentColor provides fg, androidx.compose.material3.LocalTextStyle provides textStyle) { rowContent() }
            }
        }
    }
}

/** A button with text — the most common form. */
@Composable
fun HigButton(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier, style: HigButtonStyle = HigButtonStyle.Filled,
    size: HigButtonSize = HigButtonSize.Medium, enabled: Boolean = true, destructive: Boolean = false, fullWidth: Boolean = false,
    icon: SvgIcon? = null,
) = HigButton(onClick, modifier, style, size, enabled, destructive, fullWidth) {
    if (icon != null) HigIcon(icon, size = if (size == HigButtonSize.Large) 20.dp else 17.dp)
    HigText(text, style = androidx.compose.material3.LocalTextStyle.current, maxLines = 1)
}

/** A round icon-only button (toolbars, navigation bars). Glass 44dp by default; swells slightly when pressed. */
@Composable
fun HigIconButton(
    icon: SvgIcon, onClick: () -> Unit, contentDescription: String?, modifier: Modifier = Modifier,
    style: HigButtonStyle = HigButtonStyle.Glass, enabled: Boolean = true, size: Dp = 44.dp,
) {
    val c = H.colors
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed && !H.a11y.reduceMotion) 1.1f else 1f, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow))
    val click = Modifier.size(size).clickable(interaction, null, enabled = enabled, role = Role.Button, onClick = onClick).semanticsDescription(contentDescription)
    Box(modifier.size(size).scale(scale).alpha(if (enabled) 1f else 0.4f), contentAlignment = Alignment.Center) {
        when (style) {
            HigButtonStyle.Glass, HigButtonStyle.ProminentGlass -> GlassSurface(
                click, shape = HigShapes.capsule,
                tint = if (style == HigButtonStyle.ProminentGlass) c.accent.copy(alpha = 0.88f) else Color.Unspecified,
            ) { HigIcon(icon, Modifier.align(Alignment.Center), size = size * 0.45f) }
            else -> {
                val (bg, fg) = when (style) {
                    HigButtonStyle.Filled -> c.accent to readableOn(c.accent)
                    HigButtonStyle.Tinted -> c.accent.copy(alpha = if (c.dark) 0.24f else 0.15f) to c.accent
                    HigButtonStyle.Gray -> c.tertiaryFill to c.accent
                    else -> Color.Transparent to c.accent
                }
                Box(click.clip(HigShapes.capsule).background(bg), contentAlignment = Alignment.Center) { HigIcon(icon, size = size * 0.45f, color = fg) }
            }
        }
    }
}

private fun Modifier.semanticsDescription(d: String?) = if (d == null) this else semanticsLabel(d)

internal fun Modifier.semanticsLabel(d: String) = semantics { contentDescription = d }

// ───────────────────────────── Switch ─────────────────────────────

/** The iOS 26 switch: a 64×28 track, a 38×24 capsule knob that stretches and turns glassy when pressed. On = system green (change with [onColor]). */
@Composable
fun HigSwitch(
    checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, modifier: Modifier = Modifier,
    enabled: Boolean = true, onColor: Color = H.colors.system.green,
) {
    val c = H.colors
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val track by animateColorAsState(if (checked) onColor else c.fill, tween(220))
    val thumbW by animateDpAsState(if (pressed) 46.dp else 38.dp, spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium))
    val progress by animateFloatAsState(if (checked) 1f else 0f, spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMediumLow))
    val width = 64.dp; val height = 28.dp; val pad = 2.dp
    val haptic = LocalHapticFeedback.current
    Box(
        modifier
            .heightIn(min = HigMetrics.minTouch)
            .alpha(if (enabled) 1f else 0.4f)
            .then(
                if (onCheckedChange != null) Modifier.toggleable(checked, interaction, null, enabled, Role.Switch) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); onCheckedChange(it)
                } else Modifier
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(width, height).clip(HigShapes.capsule).background(track)) {
            val travel = width - pad * 2 - thumbW
            Box(
                Modifier
                    .offset(x = pad + travel * progress, y = pad)
                    .size(thumbW, height - pad * 2)
                    .shadow(if (pressed) 0.dp else 3.dp, HigShapes.capsule, clip = false, ambientColor = Color.Black.copy(0.15f), spotColor = Color.Black.copy(0.15f))
                    .clip(HigShapes.capsule)
                    .background(if (pressed) Color.White.copy(alpha = 0.72f) else Color.White)
            )
        }
    }
}

// ───────────────────────────── Segmented control ─────────────────────────────

/**
 * The iOS 26 segmented control: a capsule track with a spring-driven thumb; tap to choose or drag the thumb and release (light haptic per segment).
 */
@Composable
fun HigSegmentedControl(
    options: List<String>, selectedIndex: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier,
    enabled: Boolean = true, height: Dp = 32.dp,
) {
    require(options.isNotEmpty()) { "HigSegmentedControl needs at least one option" }
    val c = H.colors
    val count = options.size
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val pos = remember { Animatable(selectedIndex.toFloat()) }
    var dragging by remember { mutableStateOf(false) }
    val currentSelected by rememberUpdatedState(selectedIndex)
    val currentOnSelect by rememberUpdatedState(onSelect)
    LaunchedEffect(selectedIndex) {
        if (!dragging) pos.animateTo(selectedIndex.toFloat(), spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMediumLow))
    }
    val thumbScale by animateFloatAsState(if (dragging) 1.06f else 1f, spring(dampingRatio = 0.6f))
    BoxWithConstraints(
        modifier.fillMaxWidth().height(height).clip(HigShapes.capsule).background(c.tertiaryFill).alpha(if (enabled) 1f else 0.4f)
    ) {
        val density = LocalDensity.current
        val segPx = with(density) { maxWidth.toPx() } / count
        val segW = maxWidth / count
        val inset = 2.dp
        Box(
            Modifier
                .offset { IntOffset((pos.value * segPx).roundToInt(), 0) }
                .width(segW).fillMaxHeight().padding(inset)
                .scale(thumbScale)
                .shadow(2.dp, HigShapes.capsule, clip = false, ambientColor = Color.Black.copy(0.12f), spotColor = Color.Black.copy(0.12f))
                .clip(HigShapes.capsule)
                .background(if (c.dark) Color(0xFF636366) else Color.White)
        )
        Row(
            Modifier.fillMaxSize().then(
                if (!enabled) Modifier else Modifier
                    .pointerInput(count) {
                        detectTapGestures { o ->
                            val i = HigLogic.segmentAt(o.x, size.width.toFloat(), count)
                            if (i != currentSelected) { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); currentOnSelect(i) }
                        }
                    }
                    .pointerInput(count) {
                        var acc = 0f
                        var start = 0
                        var lastSeg = 0
                        detectHorizontalDragGestures(
                            onDragStart = { acc = 0f; start = currentSelected; lastSeg = start; dragging = true },
                            onDragEnd = {
                                dragging = false
                                val i = HigLogic.settleSegment(pos.value, count)
                                scope.launch { pos.animateTo(i.toFloat(), spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMediumLow)) }
                                if (i != currentSelected) currentOnSelect(i)
                            },
                            onDragCancel = { dragging = false; scope.launch { pos.animateTo(currentSelected.toFloat()) } },
                        ) { change, dx ->
                            change.consume()
                            acc += dx
                            val p = HigLogic.thumbPosition(start, acc, size.width.toFloat() / count, count)
                            scope.launch { pos.snapTo(p) }
                            val seg = HigLogic.settleSegment(p, count)
                            if (seg != lastSeg) { lastSeg = seg; haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                        }
                    }
            ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            options.forEachIndexed { i, label ->
                val selected = i == selectedIndex
                Box(
                    Modifier.weight(1f).fillMaxHeight().selectable(selected, enabled = enabled, role = Role.Tab, onClick = { currentOnSelect(i) }, indication = null, interactionSource = null),
                    contentAlignment = Alignment.Center,
                ) {
                    HigText(
                        label, Modifier.padding(horizontal = 6.dp), maxLines = 1, color = c.label,
                        style = H.type.subheadline.copy(fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium),
                    )
                }
            }
        }
    }
}

// ───────────────────────────── Activity indicator ─────────────────────────────

/** The iOS 8-spoke spinner (UIActivityIndicatorView). [large] = 37dp, normal = 20dp. */
@Composable
fun HigActivityIndicator(modifier: Modifier = Modifier, large: Boolean = false, color: Color = H.colors.secondaryLabel) {
    val count = 8
    val t = rememberInfiniteTransition()
    val step by t.animateFloat(0f, count.toFloat(), infiniteRepeatable(tween(800, easing = LinearEasing), RepeatMode.Restart))
    val head = step.toInt()
    Canvas(modifier.progressSemantics().size(if (large) 37.dp else 20.dp)) {
        val d = size.minDimension
        val w = d * 0.09f * (if (large) 1f else 1.15f)
        val len = d * 0.28f
        val tl = Offset(center.x - w / 2, center.y - d / 2)
        for (i in 0 until count) {
            val age = (head - i + count) % count            // 0 = the newest spoke (darkest)
            val a = 1f - age * (0.85f / count)
            rotate(i * 360f / count) {
                drawRoundRect(color.copy(alpha = color.alpha * a), tl, Size(w, len), CornerRadius(w / 2))
            }
        }
    }
}

// ───────────────────────────── Stepper ─────────────────────────────

/** Stepper (− | +) 94×32. A button at a limit is dimmed. */
@Composable
fun HigStepper(
    value: Double, onValueChange: (Double) -> Unit, modifier: Modifier = Modifier,
    range: ClosedFloatingPointRange<Double> = 0.0..100.0, step: Double = 1.0, enabled: Boolean = true,
    decreaseLabel: String? = null, increaseLabel: String? = null,
) {
    val c = H.colors
    Row(modifier.size(94.dp, 32.dp).clip(RoundedCornerShape(16.dp)).background(c.tertiaryFill), verticalAlignment = Alignment.CenterVertically) {
        StepperHalf("−", enabled && value > range.start, decreaseLabel) { onValueChange(HigLogic.step(value, -step, range.start, range.endInclusive)) }
        Box(Modifier.width(HigMetrics.hairline).height(18.dp).background(c.separator))
        StepperHalf("+", enabled && value < range.endInclusive, increaseLabel) { onValueChange(HigLogic.step(value, step, range.start, range.endInclusive)) }
    }
}

@Composable
private fun RowScope.StepperHalf(symbol: String, enabled: Boolean, label: String?, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Box(
        Modifier.weight(1f).fillMaxHeight()
            .background(if (pressed) H.colors.fill else Color.Transparent)
            .clickable(interaction, null, enabled = enabled, role = Role.Button, onClick = onClick)
            .then(if (label != null) Modifier.semanticsLabel(label) else Modifier),
        contentAlignment = Alignment.Center,
    ) { HigText(symbol, style = H.type.title3, color = if (enabled) H.colors.label else H.colors.tertiaryLabel) }
}

// ───────────────────────────── Slider ─────────────────────────────

/** The iOS 26 slider: a 6dp track (the selected part in the accent), a white 38×24 capsule knob with a shadow; tap or drag. */
@Composable
fun HigSlider(
    value: Float, onValueChange: (Float) -> Unit, modifier: Modifier = Modifier,
    range: ClosedFloatingPointRange<Float> = 0f..1f, steps: Int = 0, enabled: Boolean = true,
    onValueChangeFinished: (() -> Unit)? = null,
) {
    val c = H.colors
    val thumbW = 38.dp; val thumbH = 24.dp
    val current by rememberUpdatedState(onValueChange)
    val finished by rememberUpdatedState(onValueChangeFinished)
    var dragging by remember { mutableStateOf(false) }
    val thumbScale by animateFloatAsState(if (dragging) 1.15f else 1f, spring(dampingRatio = 0.6f))
    BoxWithConstraints(modifier.fillMaxWidth().height(HigMetrics.minTouch).alpha(if (enabled) 1f else 0.4f), contentAlignment = Alignment.CenterStart) {
        val density = LocalDensity.current
        val trackPx = with(density) { (maxWidth - thumbW).toPx() }
        val halfThumb = with(density) { (thumbW / 2).toPx() }
        val f = HigLogic.fraction(value, range)
        val input = if (!enabled) Modifier else Modifier
            .pointerInput(range, steps) {
                detectTapGestures { o -> current(HigLogic.sliderValueAt(o.x - halfThumb, trackPx, range, steps)); finished?.invoke() }
            }
            .pointerInput(range, steps) {
                detectHorizontalDragGestures(
                    onDragStart = { dragging = true },
                    onDragEnd = { dragging = false; finished?.invoke() },
                    onDragCancel = { dragging = false },
                ) { change, _ -> change.consume(); current(HigLogic.sliderValueAt(change.position.x - halfThumb, trackPx, range, steps)) }
            }
        Box(Modifier.fillMaxSize().then(input), contentAlignment = Alignment.CenterStart) {
            Box(Modifier.padding(horizontal = thumbW / 2).fillMaxWidth().height(6.dp).clip(HigShapes.capsule).background(c.fill)) {
                Box(Modifier.fillMaxWidth(f).fillMaxHeight().background(c.accent))
            }
            Box(
                Modifier.offset { IntOffset((f * trackPx).roundToInt(), 0) }.size(thumbW, thumbH).scale(thumbScale)
                    .shadow(4.dp, HigShapes.capsule, clip = false, ambientColor = Color.Black.copy(0.18f), spotColor = Color.Black.copy(0.18f))
                    .clip(HigShapes.capsule).background(Color.White)
            )
        }
    }
}

/** A red number badge on a tab/cell icon. */
@Composable
fun HigBadge(count: Int, modifier: Modifier = Modifier) {
    if (count <= 0) return
    Box(
        modifier.heightIn(min = 18.dp).widthIn(min = 18.dp).clip(HigShapes.capsule).background(H.colors.destructive).padding(horizontal = 5.dp),
        contentAlignment = Alignment.Center,
    ) { HigText(if (count > 99) "99+" else count.toString(), style = H.type.caption2.copy(fontWeight = FontWeight.SemiBold), color = Color.White) }
}

