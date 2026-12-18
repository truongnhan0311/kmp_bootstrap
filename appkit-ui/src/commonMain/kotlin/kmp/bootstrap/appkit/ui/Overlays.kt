package kmp.bootstrap.appkit.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import kmp.bootstrap.appkit.Language
import kmp.bootstrap.appkit.Msg
import kmp.bootstrap.appkit.SvgIcon
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/*
 * Lớp phủ (shadcn: Dialog, Alert Dialog, Sheet/Drawer, Popover, Dropdown Menu, Context Menu, Tooltip, Sonner).
 *
 *     var ask by remember { mutableStateOf(false) }
 *     AppButton("Gỡ camera", { ask = true }, variant = ButtonVariant.Destructive)
 *     ConfirmDialog(ask, "Gỡ camera?", "Camera sẽ không còn trong danh sách.", confirmLabel = "Gỡ", destructive = true,
 *         onConfirm = { remove(); toast("Đã gỡ camera", Tone.Success) }, onDismiss = { ask = false })
 *
 * `toast(…)` gọi được từ bất cứ đâu (cả ngoài Composable); đặt `Toaster()` MỘT lần ở gốc app để hiện.
 */

// ---------- hộp thoại ----------

/** shadcn Dialog: thẻ giữa màn hình. Bấm ra ngoài hoặc nút lùi thì gọi [onDismiss]. [footer] chứa các nút (xếp sang phải). */
@Composable
fun AppDialog(
    open: Boolean,
    onDismiss: () -> Unit,
    title: String? = null,
    description: String? = null,
    footer: (@Composable () -> Unit)? = null,
    content: (@Composable ColumnScope.() -> Unit)? = null,
) {
    if (!open) return
    Dialog(onDismissRequest = onDismiss) {
        val shape = RoundedCornerShape(16.dp)
        Column(
            Modifier.widthIn(max = 440.dp).fillMaxWidth().clip(shape).background(A.colors.popover).border(BorderStroke(1.dp, A.colors.border), shape).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (title != null) Txt(title, A.type.section.copy(fontSize = 18.sp), A.colors.popoverForeground)
            if (description != null) Muted(description, A.type.body)
            content?.invoke(this)
            if (footer != null) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(space(2), Alignment.End)) { footer() }
        }
    }
}

/** shadcn Alert Dialog: hỏi xác nhận trước việc khó hoàn tác. [destructive] tô nút xác nhận màu đỏ. Bấm nút nào cũng đóng hộp. */
@Composable
fun ConfirmDialog(
    open: Boolean,
    title: String,
    message: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    confirmLabel: String = Language.text(Msg.UiConfirm),
    cancelLabel: String = Language.text(Msg.UiCancel),
    destructive: Boolean = false,
) {
    AppDialog(open, onDismiss, title, message, footer = {
        AppButton(cancelLabel, onDismiss, variant = ButtonVariant.Outline)
        AppButton(confirmLabel, { onDismiss(); onConfirm() }, variant = if (destructive) ButtonVariant.Destructive else ButtonVariant.Default)
    })
}

/** shadcn Sheet / Drawer: tấm trượt từ dưới lên (kéo xuống để đóng). Nội dung dài thì cuộn bên trong. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Sheet(open: Boolean, onDismiss: () -> Unit, title: String? = null, description: String? = null, content: @Composable ColumnScope.() -> Unit) {
    if (!open) return
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state, containerColor = A.colors.popover, contentColor = A.colors.popoverForeground) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (title != null) Txt(title, A.type.section.copy(fontSize = 18.sp), A.colors.popoverForeground)
            if (description != null) Muted(description, A.type.body)
            content()
        }
    }
}

// ---------- popover, tooltip ----------

/** Đặt khung nổi ngay dưới (hoặc trên, khi [above]) phần tử gốc, không tràn khỏi cửa sổ. */
internal class AnchorPosition(private val gap: Int, private val above: Boolean) : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset =
        anchoredOffset(anchorBounds, windowSize, popupContentSize, gap, above)
}

/** Vị trí khung nổi: căn trái theo phần tử gốc, lật lên/xuống khi không đủ chỗ, kẹp trong cửa sổ. */
fun anchoredOffset(anchor: IntRect, window: IntSize, popup: IntSize, gap: Int, above: Boolean): IntOffset {
    val x = anchor.left.coerceAtMost(window.width - popup.width).coerceAtLeast(0)
    val below = anchor.bottom + gap
    val over = anchor.top - gap - popup.height
    val y = when {
        above && over >= 0 -> over
        !above && below + popup.height <= window.height -> below
        above -> below
        over >= 0 -> over
        else -> below
    }
    return IntOffset(x, y.coerceAtMost(window.height - popup.height).coerceAtLeast(0))
}

/** shadcn Popover: khung nổi gắn vào [anchor]. Bấm ra ngoài thì [onDismiss]. */
@Composable
fun Popover(open: Boolean, onDismiss: () -> Unit, modifier: Modifier = Modifier, anchor: @Composable () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val gap = with(LocalDensity.current) { 6.dp.roundToPx() }
    Box(modifier) {
        anchor()
        if (open) Popup(popupPositionProvider = AnchorPosition(gap, above = false), onDismissRequest = onDismiss, properties = PopupProperties(focusable = true)) {
            PopupCard { content() }
        }
    }
}

@Composable
private fun PopupCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Column(modifier.widthIn(max = 320.dp).shadow(8.dp, shape).clip(shape).background(A.colors.popover).border(BorderStroke(1.dp, A.colors.border), shape).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
}

/**
 * shadcn Tooltip: chữ gợi ý hiện khi rê chuột (desktop) hoặc nhấn giữ (điện thoại). Không chặn cú bấm của nội dung bên trong.
 * Đừng đặt thông tin quan trọng chỉ trong tooltip: trên điện thoại ít ai nhấn giữ.
 */
@Composable
fun Tooltip(text: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    var shown by remember { mutableStateOf(false) }
    val gap = with(LocalDensity.current) { 6.dp.roundToPx() }
    Box(modifier.pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val e = awaitPointerEvent(PointerEventPass.Initial)
                when (e.type) {
                    PointerEventType.Enter -> shown = true
                    PointerEventType.Exit -> shown = false
                    PointerEventType.Press -> {
                        val released = withTimeoutOrNull(500) {
                            while (awaitPointerEvent(PointerEventPass.Initial).type != PointerEventType.Release) Unit
                            true
                        }
                        shown = released == null
                    }
                    else -> Unit
                }
            }
        }
    }) {
        content()
        if (shown) Popup(popupPositionProvider = AnchorPosition(gap, above = true), onDismissRequest = { shown = false }) {
            Txt(text, A.type.small, A.colors.background, Modifier.clip(RoundedCornerShape(6.dp)).background(A.colors.foreground).padding(horizontal = 8.dp, vertical = 5.dp))
        }
    }
}

// ---------- menu ----------

/** Một mục của menu. [shortcut] hiện phím tắt bên phải (desktop). */
sealed interface MenuEntry
data class MenuItem(val label: String, val onClick: () -> Unit, val icon: SvgIcon? = null, val destructive: Boolean = false,
                    val enabled: Boolean = true, val shortcut: String? = null, val checked: Boolean? = null) : MenuEntry
data object MenuSeparator : MenuEntry
data class MenuLabel(val text: String) : MenuEntry

@Composable
private fun MenuContent(items: List<MenuEntry>, close: () -> Unit) {
    val c = A.colors
    items.forEach { e ->
        when (e) {
            is MenuItem -> DropdownMenuItem(
                text = { Txt(e.label, A.type.body, if (e.destructive) c.destructive else c.popoverForeground) },
                onClick = { close(); e.onClick() }, enabled = e.enabled,
                leadingIcon = when {
                    e.checked != null -> ({ Box(Modifier.size(16.dp)) { if (e.checked) AppIcon(AppIcons.Check, size = 16.dp, color = c.primary) } })
                    e.icon != null -> ({ AppIcon(e.icon, size = 16.dp, color = if (e.destructive) c.destructive else c.mutedForeground) })
                    else -> null
                },
                trailingIcon = e.shortcut?.let { s -> { Kbd(s) } },
            )
            MenuSeparator -> Divider(Modifier.padding(vertical = 4.dp))
            is MenuLabel -> Txt(e.text, A.type.small.copy(fontWeight = FontWeight.SemiBold), c.mutedForeground, Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
        }
    }
}

/** shadcn Dropdown Menu: [trigger] nhận hàm mở menu. Thường dùng sẵn [MoreMenu]. */
@Composable
fun AppMenu(items: List<MenuEntry>, modifier: Modifier = Modifier, trigger: @Composable (open: () -> Unit) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        trigger { open = true }
        DropdownMenu(open, onDismissRequest = { open = false }, containerColor = A.colors.popover, modifier = Modifier.widthIn(min = 180.dp)) {
            MenuContent(items) { open = false }
        }
    }
}

/** Nút "⋯" mở menu (hành động phụ của một thẻ/hàng). */
@Composable
fun MoreMenu(items: List<MenuEntry>, modifier: Modifier = Modifier, label: String = Language.text(Msg.UiMore)) =
    AppMenu(items, modifier) { open -> AppIconButton(AppIcons.MoreHorizontal, label, open) }

/** shadcn Context Menu: nhấn giữ (điện thoại) hoặc chuột phải (desktop) lên [content] để mở menu tại chỗ chạm. */
@Composable
fun ContextMenuArea(items: List<MenuEntry>, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable BoxScope.() -> Unit) {
    var open by remember { mutableStateOf(false) }
    var at by remember { mutableStateOf(Offset.Zero) }
    var height by remember { mutableStateOf(0) }
    val density = LocalDensity.current
    Box(modifier.onSizeChanged { height = it.height }.pointerInput(enabled) {
        if (!enabled) return@pointerInput
        awaitPointerEventScope {
            while (true) {
                val e = awaitPointerEvent(PointerEventPass.Initial)
                if (e.type != PointerEventType.Press) continue
                val pos = e.changes.firstOrNull()?.position ?: continue
                if (e.buttons.isSecondaryPressed) { at = pos; open = true; continue }
                val released = withTimeoutOrNull(500) {
                    while (awaitPointerEvent(PointerEventPass.Initial).type != PointerEventType.Release) Unit
                    true
                }
                if (released == null) { at = pos; open = true }
            }
        }
    }) {
        content()
        DropdownMenu(open, onDismissRequest = { open = false }, containerColor = A.colors.popover,
            offset = with(density) { DpOffset(at.x.toDp(), (at.y - height).toDp()) }) {
            MenuContent(items) { open = false }
        }
    }
}

// ---------- toast (shadcn Sonner) ----------

/** Một thông báo nổi. [action] là nút trong thông báo (ví dụ "Hoàn tác"). */
data class ToastItem(val id: Long, val message: String, val tone: Tone = Tone.Neutral, val actionLabel: String? = null,
                     val onAction: (() -> Unit)? = null, val durationMs: Long = 4_000, val description: String? = null)

/** Hàng đợi thông báo: giữ tối đa [max] cái mới nhất. Không phụ thuộc Compose nên gọi được từ mọi nơi (ViewModel, coroutine). */
class ToastQueue(private val max: Int = 3) {
    private val _items = MutableStateFlow<List<ToastItem>>(emptyList())
    val items: StateFlow<List<ToastItem>> = _items.asStateFlow()
    private val nextId = MutableStateFlow(0L)

    fun show(message: String, tone: Tone = Tone.Neutral, description: String? = null, actionLabel: String? = null, onAction: (() -> Unit)? = null, durationMs: Long = 4_000): Long {
        var id = 0L
        nextId.update { id = it + 1; id }
        _items.update { (it + ToastItem(id, message, tone, actionLabel, onAction, durationMs, description)).takeLast(max) }
        return id
    }

    fun dismiss(id: Long) = _items.update { list -> list.filterNot { it.id == id } }
    fun clear() = _items.update { emptyList() }
}

/** Hàng đợi chung của app (dùng bởi [toast] và [Toaster]). */
val Toasts = ToastQueue()

/** Hiện một thông báo nổi. Trả về mã để đóng sớm bằng `Toasts.dismiss(id)`. */
fun toast(message: String, tone: Tone = Tone.Neutral, description: String? = null, actionLabel: String? = null, onAction: (() -> Unit)? = null, durationMs: Long = 4_000): Long =
    Toasts.show(message, tone, description, actionLabel, onAction, durationMs)

/** Nơi vẽ thông báo nổi: đặt MỘT lần, ở gốc app, chồng lên nội dung (ví dụ trong `Box { App(); Toaster() }`). */
@Composable
fun BoxScope.Toaster(queue: ToastQueue = Toasts, modifier: Modifier = Modifier) {
    val items by queue.items.collectAsState()
    Column(modifier.align(Alignment.BottomCenter).fillMaxWidth().widthIn(max = 480.dp).padding(16.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEach { t ->
            LaunchedEffect(t.id) { delay(t.durationMs); queue.dismiss(t.id) }
            AnimatedVisibility(true, enter = fadeIn() + slideInVertically { it / 2 }, exit = fadeOut() + slideOutVertically { it / 2 }) {
                ToastView(t) { queue.dismiss(t.id) }
            }
        }
    }
}

@Composable
private fun ToastView(t: ToastItem, close: () -> Unit) {
    val c = A.colors
    val shape = RoundedCornerShape(12.dp)
    val accent = toneColor(t.tone)
    Row(Modifier.fillMaxWidth().shadow(10.dp, shape).clip(shape).background(c.popover).border(BorderStroke(1.dp, c.border), shape).padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (t.tone != Tone.Neutral) {
            AppIcon(when (t.tone) { Tone.Success -> AppIcons.Check; Tone.Warning, Tone.Danger -> AppIcons.AlertTriangle; else -> AppIcons.Info }, size = 18.dp, color = accent)
            Box(Modifier.size(10.dp))
        }
        Column(Modifier.weight(1f)) {
            Txt(t.message, A.type.body.copy(fontWeight = FontWeight.Medium), c.popoverForeground)
            if (t.description != null) Muted(t.description)
        }
        if (t.actionLabel != null && t.onAction != null) AppButton(t.actionLabel, { close(); t.onAction.invoke() }, size = ButtonSize.Sm, variant = ButtonVariant.Outline)
        AppIconButton(AppIcons.X, Language.text(Msg.UiClose), close, size = 28.dp)
    }
}
