package kmp.bootstrap.appkit.hig

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.conflate

/*
 * Liquid Glass cho Compose 1.8 (không cần thư viện backdrop):
 *   1. `Modifier.higBackdropSource(b)` ghi nội dung phía sau (danh sách, ảnh…) vào một GraphicsLayer mỗi lần nó vẽ.
 *   2. Mỗi mảnh kính vẽ lại đúng vùng của layer đó nằm dưới nó: phóng nhẹ (khúc xạ), tăng bão hoà, làm mờ (BlurEffect),
 *      phủ màu kính, ánh bóng dọc, viền sáng 0.5dp, bóng đổ mềm.
 *   3. Màu chữ/icon trên kính đổi đen/trắng theo độ sáng trung bình của nền (lấy mẫu 5×5, 300ms một lần).
 *
 * Giới hạn (nói thẳng): không có khúc xạ theo pháp tuyến cạnh như iOS 26 thật (cần RuntimeShader). Blur trên Android cần API 31+;
 * dưới đó và khi `reduceTransparency` thì kính là nền gần đục. Nguồn và kính phải là anh em (kính KHÔNG nằm trong nguồn) —
 * kính lỡ nằm trong nguồn chỉ vẽ màu phủ, không đệ quy.
 */

/** Nơi giữ ảnh của nội dung phía sau kính. Tạo bằng [rememberHigBackdrop]. */
@Stable
class HigBackdrop internal constructor(internal val layer: GraphicsLayer) {
    internal var sourceOffset by mutableStateOf(Offset.Zero)
    internal var sourceSize by mutableStateOf(IntSize.Zero)
    /** Tăng mỗi lần nguồn vẽ lại → kính đọc giá trị này trong pha vẽ nên vẽ lại theo. */
    internal var version by mutableIntStateOf(0)
    internal var recording = false
}

@Composable
fun rememberHigBackdrop(): HigBackdrop {
    val layer = rememberGraphicsLayer()
    return remember(layer) { HigBackdrop(layer) }
}

/** Backdrop mặc định cho kính bên dưới (HigScaffold cung cấp). `null` = kính không có gì để làm mờ → dùng nền gần đục. */
val LocalHigBackdrop = staticCompositionLocalOf<HigBackdrop?> { null }

/** Đánh dấu nội dung làm nền cho kính. Bên trong nguồn, LocalHigBackdrop bị gỡ để kính lồng không tự soi chính nó. */
fun Modifier.higBackdropSource(backdrop: HigBackdrop): Modifier = this
    .onGloballyPositioned { backdrop.sourceOffset = it.positionInRoot(); backdrop.sourceSize = it.size }
    .drawWithContent {
        backdrop.recording = true
        try {
            backdrop.layer.record { this@drawWithContent.drawContent() }
        } finally { backdrop.recording = false }
        drawLayer(backdrop.layer)
        backdrop.version++
    }

/** Thông số kính — mặc định lấy từ Compose-HIG (CupertinoGlassDefaults). */
data class GlassStyle(
    val blur: Dp = 16.dp,
    val refraction: Float = 0.04f,       // phóng nội dung phía sau thêm 4% quanh tâm: cảm giác thấu kính
    val saturation: Float = 1.2f,
    val rimWidth: Dp = 0.5.dp,
    val shadowElevation: Dp = 6.dp,
    val sheen: Boolean = true,
)

/** Màu phủ kính theo HIG: sáng = trắng 38%, tối = xám 36%; không có backdrop/ giảm trong suốt = panel gần đục. */
fun glassTint(dark: Boolean, hasBackdrop: Boolean, reduceTransparency: Boolean): Color = when {
    reduceTransparency -> if (dark) Color(0xFF2C2C2E) else Color(0xFFF2F2F7)
    !hasBackdrop -> if (dark) Color(0xFF3A3D43).copy(alpha = 0.86f) else Color(0xFFF7F7F9).copy(alpha = 0.82f)
    dark -> Color(0xFF6C7076).copy(alpha = 0.36f)
    else -> Color.White.copy(alpha = 0.38f)
}

/** Nền sáng (luminance > 0.5) → chữ đen; nền tối → chữ trắng. Có vùng trễ 0.06 để không nhấp nháy khi nền ở giữa. */
fun glassContentColor(luminance: Double, previousIsDark: Boolean? = null): Color {
    val hysteresis = 0.06
    val darkContent = when (previousIsDark) {
        true -> luminance > 0.5 - hysteresis
        false -> luminance > 0.5 + hysteresis
        null -> luminance > 0.5
    }
    return if (darkContent) Color.Black else Color.White
}

/** Độ sáng trung bình (WCAG) của các điểm ARGB; điểm trong suốt được trộn lên [fallback]. */
fun averageLuminance(argb: IntArray, fallback: Color): Double {
    if (argb.isEmpty()) return relativeLuminance(fallback)
    var sum = 0.0
    for (p in argb) sum += relativeLuminance(Color(p).over(fallback))
    return sum / argb.size
}

/**
 * Vẽ kính sau nội dung của phần tử. Dùng trực tiếp khi tự dựng control; component có sẵn đã gọi hộ.
 * [tint] = màu phủ thêm (nút tinted/ prominent), [backdrop] = null → nền gần đục.
 */
@Composable
fun Modifier.liquidGlass(
    shape: Shape,
    backdrop: HigBackdrop? = LocalHigBackdrop.current,
    tint: Color = Color.Unspecified,
    style: GlassStyle = GlassStyle(),
): Modifier {
    val colors = H.colors
    val a11y = H.a11y
    val useBackdrop = backdrop != null && !a11y.reduceTransparency
    val base = glassTint(colors.dark, useBackdrop, a11y.reduceTransparency)
    val blurLayer = rememberGraphicsLayer()
    val pos = remember { PositionHolder() }
    val sheen = remember {
        Brush.verticalGradient(0f to Color.White.copy(alpha = 0.14f), 0.45f to Color.Transparent, 1f to Color.White.copy(alpha = 0.02f))
    }
    val rimAlpha = if (useBackdrop) 0.55f else 0.45f
    val shadowColor = Color.Black.copy(alpha = if (colors.dark) 0.12f else 0.06f)
    return this
        // Always its own layer (even with no shadow): the glass redraws on every `backdrop.version` change, and without a
        // layer of its own that redraw would also re-record its parent, which holds the source (sibling). Not provable in
        // desktop tests (ImageComposeScene redraws everything each frame); kept because `shadow(0.dp)` drops the layer.
        .graphicsLayer {
            shadowElevation = style.shadowElevation.toPx()
            this.shape = shape
            clip = false
            ambientShadowColor = shadowColor
            spotShadowColor = shadowColor
        }
        .onGloballyPositioned { pos.offset = it.positionInRoot() }
        .drawBehind {
            val outline = shape.createOutline(size, layoutDirection, this)
            if (backdrop != null && useBackdrop && !backdrop.recording) {
                backdrop.version // đọc để vẽ lại khi nguồn đổi
                drawBackdrop(backdrop, blurLayer, pos.offset, outline, style)
            }
            drawOutline(outline, base)
            if (tint.isSpecified) drawOutline(outline, tint)
            if (style.sheen) drawOutline(outline, sheen)
            drawRim(outline, style.rimWidth.toPx(), rimAlpha)
        }
}

private class PositionHolder { var offset: Offset = Offset.Zero }

private val Color.isSpecified get() = this != Color.Unspecified

private fun DrawScope.drawBackdrop(b: HigBackdrop, layer: GraphicsLayer, at: Offset, outline: Outline, style: GlassStyle) {
    val w = size.width.toInt(); val h = size.height.toInt()
    if (w <= 0 || h <= 0 || b.sourceSize == IntSize.Zero) return
    val rel = at - b.sourceOffset
    val k = 1f + style.refraction
    layer.record(IntSize(w, h)) {
        scale(k, k, pivot = Offset(size.width / 2, size.height / 2)) {
            translate(-rel.x, -rel.y) { drawLayer(b.layer) }
        }
    }
    val r = style.blur.toPx()
    layer.renderEffect = if (r > 0f) BlurEffect(r, r, TileMode.Clamp) else null
    layer.colorFilter = if (style.saturation != 1f) ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(style.saturation) }) else null
    clipPath(outline.asPath()) { drawLayer(layer) }
}

/** Viền sáng: sáng ở trên-trái, nhạt ở giữa, sáng nhẹ lại ở dưới-phải — như ánh đèn trên mép kính. */
private fun DrawScope.drawRim(outline: Outline, width: Float, alpha: Float) {
    val rim = Brush.linearGradient(
        0f to Color.White.copy(alpha = alpha),
        0.4f to Color.White.copy(alpha = alpha * 0.15f),
        0.6f to Color.White.copy(alpha = alpha * 0.15f),
        1f to Color.White.copy(alpha = alpha * 0.6f),
        start = Offset.Zero, end = Offset(size.width, size.height),
    )
    drawOutline(outline, rim, style = Stroke(width))
}

private fun Outline.asPath(): Path = when (this) {
    is Outline.Generic -> path
    is Outline.Rectangle -> Path().apply { addRect(rect) }
    is Outline.Rounded -> Path().apply { addRoundRect(roundRect) }
}

/**
 * Mặt kính có nội dung. Màu chữ/icon bên trong ([LocalHigContentColor]) đổi theo độ sáng nền khi [adaptiveContent] bật.
 */
@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = HigShapes.capsule,
    backdrop: HigBackdrop? = LocalHigBackdrop.current,
    tint: Color = Color.Unspecified,
    style: GlassStyle = GlassStyle(),
    adaptiveContent: Boolean = true,
    contentColor: Color = Color.Unspecified,
    content: @Composable BoxScope.() -> Unit,
) {
    val colors = H.colors
    var sampled by remember { mutableStateOf<Color?>(null) }
    val pos = remember { PositionState() }
    if (adaptiveContent && backdrop != null && contentColor == Color.Unspecified && tint == Color.Unspecified && !H.a11y.reduceTransparency) {
        val sample = rememberGraphicsLayer()
        val fallback by rememberUpdatedState(colors.background)
        LaunchedEffect(backdrop, sample) {
            // Sample only when the backdrop redraws or the glass moves/resizes; an idle screen costs nothing.
            // A constantly changing backdrop (scrolling) → at most once every [GlassSampleEveryMs].
            snapshotFlow { Triple(backdrop.version, pos.offset, pos.size) }.conflate().collect { (_, at, s) ->
                if (s.width > 0f && s.height > 0f && backdrop.sourceSize != IntSize.Zero) {
                    val rel = at - backdrop.sourceOffset
                    sample.record(androidx.compose.ui.unit.Density(1f), androidx.compose.ui.unit.LayoutDirection.Ltr, IntSize(5, 5)) {
                        scale(5f / s.width, 5f / s.height, Offset.Zero) { translate(-rel.x, -rel.y) { drawLayer(backdrop.layer) } }
                    }
                    val lum = runCatching {
                        val px = sample.toImageBitmap().toPixelMap()
                        val arr = IntArray(px.width * px.height) { i -> px[i % px.width, i / px.width].toArgbInt() }
                        averageLuminance(arr, fallback)
                    }.getOrNull()
                    glassSamples++
                    if (lum != null) sampled = glassContentColor(lum, sampled?.let { it == Color.Black })
                }
                delay(GlassSampleEveryMs)
            }
        }
    }
    val fg = when {
        contentColor != Color.Unspecified -> contentColor
        tint != Color.Unspecified -> readableOn(tint.over(colors.background))
        else -> sampled ?: colors.label
    }
    CompositionLocalProvider(LocalHigContentColor provides fg) {
        Box(
            modifier
                .onGloballyPositioned { pos.offset = it.positionInRoot(); pos.size = Size(it.size.width.toFloat(), it.size.height.toFloat()) }
                .liquidGlass(shape, backdrop, tint, style),
            propagateMinConstraints = false,
            content = content,
        )
    }
}

/** Glass position/size as state: moving glass is re-sampled even over a static backdrop. */
private class PositionState {
    var offset by mutableStateOf(Offset.Zero)
    var size by mutableStateOf(Size.Zero)
}

/** Minimum time between two background samples while the backdrop keeps changing. */
internal const val GlassSampleEveryMs = 300L

/** Number of samples taken (for tests: stays the same on an idle screen). */
internal var glassSamples = 0

private fun Color.toArgbInt(): Int {
    val a = (alpha * 255 + 0.5f).toInt(); val r = (red * 255 + 0.5f).toInt(); val g = (green * 255 + 0.5f).toInt(); val b = (blue * 255 + 0.5f).toInt()
    return (a shl 24) or (r shl 16) or (g shl 8) or b
}
