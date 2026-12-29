package kmp.bootstrap.appkit.hig

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kmp.bootstrap.appkit.SvgIcon
import kmp.bootstrap.appkit.ui.AppIcons
import kotlin.math.roundToInt

// ───────────────────────────── Scaffold ─────────────────────────────

/**
 * The HIG screen frame: content runs UNDER the top/bottom bars (glass) and is recorded as their backdrop.
 * [content] receives padding = bar heights + safe area; pass it to a LazyColumn's `contentPadding` to scroll under the glass.
 */
/**
 * The space the bars of the nearest [HigScaffold] take (top bar height, floating tab bar height). Screens nested deep inside
 * the content read it to keep their last item and floating buttons clear of the glass tab bar, without the padding being passed
 * down by hand. Zero outside a scaffold.
 */
val LocalHigScaffoldPadding = androidx.compose.runtime.staticCompositionLocalOf { PaddingValues(0.dp) }

@Composable
fun HigScaffold(
    modifier: Modifier = Modifier,
    topBar: @Composable () -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    background: Color = H.colors.groupedBackground,
    content: @Composable (PaddingValues) -> Unit,
) {
    val backdrop = rememberHigBackdrop()
    var topH by remember { mutableIntStateOf(0) }
    var bottomH by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    Box(modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().higBackdropSource(backdrop).background(background)) {
            CompositionLocalProvider(LocalHigBackdrop provides null) {
                val padding = with(density) { PaddingValues(top = topH.toDp(), bottom = bottomH.toDp()) }
                CompositionLocalProvider(LocalHigScaffoldPadding provides padding) { content(padding) }
            }
        }
        CompositionLocalProvider(LocalHigBackdrop provides backdrop) {
            Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().onSizeChanged { topH = it.height }) { topBar() }
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().onSizeChanged { bottomH = it.height }) { bottomBar() }
        }
    }
}

// ───────────────────────────── Navigation bar ─────────────────────────────

/** How collapsed the large title is (0..1) for a LazyColumn: make [HigLargeTitle] the first item. */
@Composable
fun rememberLargeTitleCollapse(state: LazyListState, titleHeight: Dp = 52.dp): State<Float> {
    val px = with(LocalDensity.current) { titleHeight.toPx() }
    return remember(state, px) {
        derivedStateOf { if (state.firstVisibleItemIndex > 0) 1f else HigLogic.largeTitleCollapse(state.firstVisibleItemScrollOffset.toFloat(), px) }
    }
}

/** The same for a Column + verticalScroll. */
@Composable
fun rememberLargeTitleCollapse(state: ScrollState, titleHeight: Dp = 52.dp): State<Float> {
    val px = with(LocalDensity.current) { titleHeight.toPx() }
    return remember(state, px) { derivedStateOf { HigLogic.largeTitleCollapse(state.value.toFloat(), px) } }
}

/** The large title (34pt Bold) — the first list item, scrolling with the content like UIKit. */
@Composable
fun HigLargeTitle(text: String, modifier: Modifier = Modifier) =
    HigText(text, modifier.fillMaxWidth().height(52.dp).padding(horizontal = HigMetrics.margin), style = H.type.largeTitle, color = H.colors.label, maxLines = 1)

/**
 * The iOS 26 navigation bar: no solid background — buttons are floating glass, a small centered title fades in once the large title scrolled away
 * ([collapse] from [rememberLargeTitleCollapse]; without a large title use 1f). A fading strip at the top (scroll edge effect)
 * keeps text readable while content runs underneath.
 */
@Composable
fun HigNavigationBar(
    title: String,
    modifier: Modifier = Modifier,
    collapse: Float = 1f,
    leading: @Composable RowScope.() -> Unit = {},
    trailing: @Composable RowScope.() -> Unit = {},
) {
    val c = H.colors
    val edge = Brush.verticalGradient(0f to c.groupedBackground.copy(alpha = 0.92f), 0.7f to c.groupedBackground.copy(alpha = 0.6f * collapse), 1f to Color.Transparent)
    Box(modifier.fillMaxWidth().background(edge).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))) {
        Row(
            Modifier.fillMaxWidth().height(HigMetrics.navBarHeight).padding(horizontal = HigMetrics.margin),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, content = leading)
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically, content = trailing)
        }
        HigText(
            title, Modifier.align(Alignment.Center).padding(horizontal = 110.dp).alpha(HigLogic.inlineTitleAlpha(collapse)),
            style = H.type.headline, color = c.label, maxLines = 1,
        )
    }
}

/** The iOS 26 back button: a glass circle with a ‹ chevron. */
@Composable
fun HigBackButton(onClick: () -> Unit, contentDescription: String, modifier: Modifier = Modifier) =
    HigIconButton(AppIcons.ArrowLeft, onClick, contentDescription, modifier)

// ───────────────────────────── Tab bar ─────────────────────────────

data class HigTab(val label: String, val icon: SvgIcon, val badge: Int = 0)

/**
 * The iOS 26 tab bar: a floating glass capsule over the content; the selected tab has a bright pill that springs along and the accent color.
 * [accessory] (optional) = a separate round glass button on the right, e.g. Search.
 */
@Composable
fun HigTabBar(
    tabs: List<HigTab>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier,
    accessory: (@Composable () -> Unit)? = null,
) {
    require(tabs.isNotEmpty()) { "HigTabBar needs at least one tab" }
    val c = H.colors
    Row(
        modifier.fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
            .padding(start = 20.dp, end = 20.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        GlassSurface(Modifier.weight(1f).height(HigMetrics.tabBarHeight), shape = HigShapes.capsule, adaptiveContent = false) {
            BoxWithConstraints(Modifier.fillMaxSize().padding(4.dp)) {
                val w = maxWidth / tabs.size
                val x by animateDpAsState(w * selected, spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow))
                Box(Modifier.offset { IntOffset(x.roundToPx(), 0) }.width(w).fillMaxHeight().clip(HigShapes.capsule).background(c.fill.copy(alpha = c.fill.alpha * 0.9f)))
                Row(Modifier.fillMaxSize()) {
                    tabs.forEachIndexed { i, t ->
                        val sel = i == selected
                        val color by animateColorAsState(if (sel) c.accent else c.label)
                        Column(
                            Modifier.weight(1f).fillMaxHeight()
                                .selectable(sel, interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Tab) { onSelect(i) },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Box {
                                HigIcon(t.icon, size = 24.dp, color = color)
                                if (t.badge > 0) HigBadge(t.badge, Modifier.align(Alignment.TopEnd).offset(x = 10.dp, y = (-6).dp))
                            }
                            Spacer(Modifier.height(2.dp))
                            HigText(t.label, style = H.type.caption2.copy(fontWeight = FontWeight.SemiBold), color = color, maxLines = 1)
                        }
                    }
                }
            }
        }
        if (accessory != null) accessory()
    }
}

// ───────────────────────────── Search & text field ─────────────────────────────

/** A 36dp capsule search field: magnifier, placeholder, clear button when there is text. [placeholder]/[clearLabel] come from the app's Language. */
@Composable
fun HigSearchField(
    value: String, onValueChange: (String) -> Unit, placeholder: String, clearLabel: String,
    modifier: Modifier = Modifier, onSearch: ((String) -> Unit)? = null,
) {
    val c = H.colors
    Row(
        modifier.fillMaxWidth().height(36.dp).clip(HigShapes.capsule).background(c.tertiaryFill).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        HigIcon(AppIcons.Search, size = 17.dp, color = c.secondaryLabel)
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) HigText(placeholder, style = H.type.body, color = c.placeholder, maxLines = 1)
            BasicTextField(
                value, onValueChange, Modifier.fillMaxWidth(), singleLine = true,
                textStyle = H.type.body.copy(color = c.label), cursorBrush = SolidColor(c.accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSearch?.invoke(value) }),
            )
        }
        if (value.isNotEmpty()) {
            Box(
                Modifier.size(18.dp).clip(HigShapes.capsule).background(c.secondaryLabel.copy(alpha = 0.5f))
                    .clickable(role = Role.Button) { onValueChange("") }.semanticsLabel(clearLabel),
                contentAlignment = Alignment.Center,
            ) { HigIcon(AppIcons.X, size = 11.dp, color = c.secondaryGroupedBackground) }
        }
    }
}

/** A text field inside a section row (Settings-style form): optional label on the left, grey placeholder. */
@Composable
fun HigTextField(
    value: String, onValueChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier,
    label: String? = null, keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    visualTransformation: androidx.compose.ui.text.input.VisualTransformation = androidx.compose.ui.text.input.VisualTransformation.None,
) {
    val c = H.colors
    Row(
        modifier.fillMaxWidth().height(HigMetrics.rowMinHeight - 8.dp).padding(horizontal = HigMetrics.margin),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (label != null) HigText(label, Modifier.width(100.dp), color = c.label, maxLines = 1)
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) HigText(placeholder, color = c.placeholder, maxLines = 1)
            BasicTextField(
                value, onValueChange, Modifier.fillMaxWidth(), singleLine = true, textStyle = H.type.body.copy(color = c.label),
                cursorBrush = SolidColor(c.accent), keyboardOptions = keyboardOptions, visualTransformation = visualTransformation,
            )
        }
    }
}
