package kmp.bootstrap.appkit.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kmp.bootstrap.appkit.SvgIcon

/*
 * Hàng, nút và chữ (shadcn: Item, Button Group, Toggle, Kbd, Badge, Card, Separator, Typography, Avatar).
 *
 *     SettingsGroup("Camera", footer = "Tắt để camera không gửi thông báo.") {
 *         row("Tên", value = "Phòng khách", icon = AppIcons.Home, onClick = { … })
 *         switch("Phát hiện chuyển động", checked = motion, onChange = { motion = it })
 *         row("Gỡ camera", destructive = true, chevron = false, onClick = { … })
 *     }
 */

// ---------- màu theo ý nghĩa ----------

/** Ý nghĩa của một thông báo/nhãn. Thành công/cảnh báo lấy token `success`/`warning` nếu theme có, không thì rơi về màu gần nhất. */
enum class Tone { Neutral, Info, Success, Warning, Danger }

/** Màu của [tone] theo theme hiện tại (không có màu cứng). */
@Composable
fun toneColor(tone: Tone): Color {
    val c = A.colors
    return when (tone) {
        Tone.Neutral -> c.mutedForeground
        Tone.Info -> c.primary
        Tone.Success -> c.extra["success"] ?: c.primary
        Tone.Warning -> c.extra["warning"] ?: c.destructive
        Tone.Danger -> c.destructive
    }
}

// ---------- nút ----------

/** Nút tròn chỉ có icon. [label] là nhãn trợ năng (đọc cho người khiếm thị), bắt buộc vì nút không có chữ. */
@Composable
fun AppIconButton(
    icon: SvgIcon,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: ButtonVariant = ButtonVariant.Ghost,
    size: Dp = 36.dp,
    enabled: Boolean = true,
) {
    val c = A.colors
    val bg = when (variant) { ButtonVariant.Default -> c.primary; ButtonVariant.Secondary -> c.secondary; else -> Color.Transparent }
    val fg = when (variant) { ButtonVariant.Default -> c.primaryForeground; ButtonVariant.Secondary -> c.secondaryForeground; ButtonVariant.Destructive -> c.destructive; else -> c.foreground }
    val line = if (variant == ButtonVariant.Outline) c.border else Color.Transparent
    val alpha = if (enabled) 1f else 0.5f
    Box(
        modifier.size(size).clip(CircleShape).background(bg.copy(alpha = bg.alpha * alpha)).border(BorderStroke(1.dp, line), CircleShape)
            .then(if (enabled) Modifier.clickable(onClickLabel = label, role = Role.Button, onClick = onClick) else Modifier)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { AppIcon(icon, size = size * 0.5f, color = fg.copy(alpha = alpha)) }
}

/** Một nút trong [ButtonGroup]. */
data class GroupButton(val label: String, val onClick: () -> Unit, val icon: SvgIcon? = null, val enabled: Boolean = true)

/** shadcn Button Group: các nút dính liền nhau, chung viền (ví dụ "Sao chép | Chia sẻ | Xoá"). */
@Composable
fun ButtonGroup(buttons: List<GroupButton>, modifier: Modifier = Modifier, size: ButtonSize = ButtonSize.Sm) {
    val c = A.colors
    val shape = RoundedCornerShape(10.dp)
    Row(modifier.clip(shape).border(BorderStroke(1.dp, c.border), shape), verticalAlignment = Alignment.CenterVertically) {
        buttons.forEachIndexed { i, b ->
            if (i > 0) Box(Modifier.width(1.dp).height((size.font + size.padV * 2).dp).background(c.border))
            val alpha = if (b.enabled) 1f else 0.5f
            Row(
                Modifier.then(if (b.enabled) Modifier.clickable(role = Role.Button, onClick = b.onClick) else Modifier).padding(horizontal = size.padH.dp, vertical = size.padV.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (b.icon != null) { AppIcon(b.icon, size = (size.font + 2).dp, color = c.foreground.copy(alpha = alpha)); Box(Modifier.size(6.dp)) }
                Txt(b.label, A.type.body.copy(fontSize = size.font.sp), c.foreground.copy(alpha = alpha))
            }
        }
    }
}

/** shadcn Toggle: nút bật/tắt một trạng thái (tắt tiếng, ghim). Đang bật thì nền `muted`. */
@Composable
fun Toggle(pressed: Boolean, onPressedChange: (Boolean) -> Unit, label: String, modifier: Modifier = Modifier, icon: SvgIcon? = null, showLabel: Boolean = true, enabled: Boolean = true) {
    val c = A.colors
    val shape = RoundedCornerShape(10.dp)
    Row(
        modifier.clip(shape).background(if (pressed) c.muted else Color.Transparent).border(BorderStroke(1.dp, if (pressed) c.border else Color.Transparent), shape)
            .then(if (enabled) Modifier.clickable(role = Role.Switch, onClickLabel = label) { onPressedChange(!pressed) } else Modifier)
            .semantics { contentDescription = label }
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val fg = (if (pressed) c.foreground else c.mutedForeground).copy(alpha = if (enabled) 1f else 0.5f)
        if (icon != null) AppIcon(icon, size = 18.dp, color = fg)
        if (icon != null && showLabel) Box(Modifier.size(6.dp))
        if (showLabel || icon == null) Txt(label, A.type.body, fg)
    }
}

/** shadcn Kbd: phím tắt (bản desktop), ví dụ `Kbd("⌘K")`. */
@Composable
fun Kbd(text: String, modifier: Modifier = Modifier) {
    val c = A.colors
    Txt(text, A.type.numeric.copy(fontSize = 12.sp), c.mutedForeground,
        modifier.clip(RoundedCornerShape(5.dp)).background(c.muted).border(BorderStroke(1.dp, c.border), RoundedCornerShape(5.dp)).padding(horizontal = 6.dp, vertical = 1.dp))
}

// ---------- nhãn ----------

/** Kiểu của Badge (shadcn `variant`). */
enum class BadgeVariant { Default, Secondary, Outline, Destructive }

@Composable
fun Badge(text: String, variant: BadgeVariant, modifier: Modifier = Modifier) {
    val c = A.colors
    val shape = RoundedCornerShape(50)
    val (bg, fg, line) = when (variant) {
        BadgeVariant.Default -> Triple(c.primary, c.primaryForeground, c.primary)
        BadgeVariant.Secondary -> Triple(c.secondary, c.secondaryForeground, c.secondary)
        BadgeVariant.Outline -> Triple(Color.Transparent, c.foreground, c.border)
        BadgeVariant.Destructive -> Triple(c.destructive, c.destructiveForeground, c.destructive)
    }
    Txt(text, A.type.tiny.copy(fontWeight = FontWeight.Medium), fg, modifier.clip(shape).background(bg).border(BorderStroke(1.dp, line), shape).padding(horizontal = 8.dp, vertical = 2.dp))
}

/** Nhãn trạng thái: chấm màu + chữ ("Trực tuyến", "Mất kết nối"). */
@Composable
fun StatusPill(text: String, tone: Tone = Tone.Neutral, modifier: Modifier = Modifier) {
    val color = toneColor(tone)
    val shape = RoundedCornerShape(50)
    Row(modifier.clip(shape).background(color.copy(alpha = 0.12f)).padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(color))
        Box(Modifier.size(6.dp))
        Txt(text, A.type.small.copy(fontWeight = FontWeight.Medium), color)
    }
}

/** Nhóm ảnh đại diện chồng lên nhau; quá [max] người thì ô cuối là "+N". */
@Composable
fun AvatarGroup(names: List<String>, modifier: Modifier = Modifier, images: List<ImageBitmap?> = emptyList(), max: Int = 4, size: Int = 28) {
    val shown = names.take(max)
    val rest = names.size - shown.size
    Row(modifier) {
        shown.forEachIndexed { i, n -> Avatar(n, images.getOrNull(i), size, Modifier.offset(x = (-8 * i).dp)) }
        if (rest > 0) Box(Modifier.offset(x = (-8 * shown.size).dp).size(size.dp).clip(CircleShape).background(A.colors.muted), contentAlignment = Alignment.Center) {
            Txt("+$rest", A.type.tiny, A.colors.mutedForeground)
        }
    }
}

// ---------- thẻ (các phần của shadcn Card) ----------

/** Đầu thẻ: tiêu đề, mô tả, và [action] (nút nhỏ) ở góc phải. Dùng trong [AppCard]. */
@Composable
fun CardHeader(title: String, description: String? = null, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    Row(modifier.fillMaxWidth().pb(3), verticalAlignment = Alignment.Top) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            CardTitle(title)
            if (description != null) CardDescription(description)
        }
        if (action != null) action()
    }
}

@Composable fun CardTitle(text: String, modifier: Modifier = Modifier) = Txt(text, A.type.section.copy(fontSize = 16.sp), modifier = modifier)
@Composable fun CardDescription(text: String, modifier: Modifier = Modifier) = Muted(text, A.type.body, modifier)

/** Chân thẻ: các nút xếp sang phải, có đường kẻ phía trên. */
@Composable
fun CardFooter(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Column(modifier.fillMaxWidth().pt(3)) {
        Divider()
        Row(Modifier.fillMaxWidth().pt(3), horizontalArrangement = Arrangement.spacedBy(space(2), Alignment.End), verticalAlignment = Alignment.CenterVertically, content = content)
    }
}

// ---------- đường kẻ ----------

/** Đường kẻ dọc (giữa các mục trên cùng một hàng). */
@Composable fun VerticalDivider(height: Dp = 20.dp, modifier: Modifier = Modifier) = Box(modifier.width(1.dp).height(height).background(A.colors.border))

/** Đường kẻ có chữ ở giữa: ──── hoặc ────. */
@Composable
fun TextDivider(text: String, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Divider(Modifier.weight(1f)); Muted(text, A.type.small, Modifier.px(3)); Divider(Modifier.weight(1f))
    }
}

// ---------- chữ (shadcn Typography) ----------

@Composable fun H1(text: String, modifier: Modifier = Modifier) = Txt(text, A.type.title.copy(fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.ExtraBold), modifier = modifier)
@Composable fun H2(text: String, modifier: Modifier = Modifier) = Txt(text, A.type.title.copy(fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.SemiBold), modifier = modifier)
@Composable fun H3(text: String, modifier: Modifier = Modifier) = Txt(text, A.type.title.copy(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold), modifier = modifier)
@Composable fun H4(text: String, modifier: Modifier = Modifier) = Txt(text, A.type.section.copy(fontSize = 17.sp, lineHeight = 22.sp), modifier = modifier)

/** Câu dẫn lớn, màu nhạt (dưới tiêu đề trang). */
@Composable fun Lead(text: String, modifier: Modifier = Modifier) = Txt(text, A.type.body.copy(fontSize = 17.sp, lineHeight = 24.sp), A.colors.mutedForeground, modifier)

/** Trích dẫn: vạch trái + chữ nghiêng. */
@Composable
fun Blockquote(text: String, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth()) {
        Box(Modifier.width(3.dp).height(IntrinsicLine).background(A.colors.border))
        Txt(text, A.type.prose.copy(fontStyle = androidx.compose.ui.text.font.FontStyle.Italic), modifier = Modifier.pl(3))
    }
}
private val IntrinsicLine = 40.dp

/** Danh sách gạch đầu dòng. */
@Composable
fun BulletList(items: List<String>, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        items.forEach { Row { Txt("•", A.type.body, A.colors.mutedForeground, Modifier.pr(2)); Txt(it, A.type.body) } }
    }
}

/** Mã trong dòng (tên lệnh, mã lỗi). */
@Composable
fun InlineCode(text: String, modifier: Modifier = Modifier) =
    Txt(text, A.type.numeric.copy(fontSize = 13.sp), A.colors.foreground, modifier.clip(RoundedCornerShape(4.dp)).background(A.colors.muted).padding(horizontal = 4.dp, vertical = 1.dp))

// ---------- hàng cài đặt (shadcn Item) ----------

/**
 * Một hàng: icon, tiêu đề, mô tả, giá trị bên phải và mũi tên (khi bấm được) hoặc [trailing] tuỳ ý.
 * [destructive] tô màu đỏ cho hành động xoá/gỡ.
 */
@Composable
fun SettingsRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: SvgIcon? = null,
    value: String? = null,
    onClick: (() -> Unit)? = null,
    chevron: Boolean = onClick != null,
    destructive: Boolean = false,
    enabled: Boolean = true,
    trailing: (@Composable () -> Unit)? = null,
) {
    val c = A.colors
    val alpha = if (enabled) 1f else 0.5f
    val fg = (if (destructive) c.destructive else c.foreground).copy(alpha = alpha)
    Row(
        modifier.fillMaxWidth().then(if (onClick != null && enabled) Modifier.clickable(role = Role.Button, onClickLabel = title, onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) { AppIcon(icon, size = 20.dp, color = if (destructive) fg else c.mutedForeground.copy(alpha = alpha)); Box(Modifier.size(12.dp)) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Txt(title, A.type.body.copy(fontSize = 15.sp), fg)
            if (subtitle != null) Muted(subtitle, A.type.small)
        }
        if (value != null) { Box(Modifier.size(8.dp)); Txt(value, A.type.body, c.mutedForeground.copy(alpha = alpha), maxLines = 1) }
        if (trailing != null) { Box(Modifier.size(8.dp)); trailing() }
        if (chevron && trailing == null) { Box(Modifier.size(4.dp)); AppIcon(AppIcons.ChevronRight, size = 18.dp, color = c.mutedForeground.copy(alpha = alpha)) }
    }
}

/** Nơi khai các hàng của [SettingsGroup]. Các hàng tự có đường kẻ ngăn cách. */
class SettingsScope {
    internal val rows = mutableListOf<@Composable () -> Unit>()

    /** Hàng thường: bấm mở trang khác (mũi tên) hoặc chỉ hiện giá trị. */
    fun row(title: String, subtitle: String? = null, icon: SvgIcon? = null, value: String? = null, destructive: Boolean = false,
            enabled: Boolean = true, chevron: Boolean? = null, onClick: (() -> Unit)? = null) {
        rows += { SettingsRow(title, subtitle = subtitle, icon = icon, value = value, onClick = onClick, chevron = chevron ?: (onClick != null), destructive = destructive, enabled = enabled) }
    }

    /** Hàng có công tắc; bấm cả hàng cũng đổi công tắc. */
    fun switch(title: String, checked: Boolean, onChange: (Boolean) -> Unit, subtitle: String? = null, icon: SvgIcon? = null, enabled: Boolean = true) {
        rows += { SettingsRow(title, subtitle = subtitle, icon = icon, enabled = enabled, onClick = { onChange(!checked) }, chevron = false,
            trailing = { AppSwitch(checked, onChange, enabled = enabled, label = title) }) }
    }

    /** Hàng tự vẽ (vẫn có đường kẻ ngăn cách). */
    fun item(content: @Composable () -> Unit) { rows += content }
}

/** Nhóm cài đặt kiểu iOS/shadcn: nhãn nhóm, thẻ chứa các hàng ngăn bằng đường kẻ, chú thích dưới nhóm. */
@Composable
fun SettingsGroup(title: String? = null, modifier: Modifier = Modifier, footer: String? = null, content: SettingsScope.() -> Unit) {
    val rows = SettingsScope().apply(content).rows
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (title != null) Txt(title.uppercase(), A.type.tiny.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.6.sp), A.colors.mutedForeground, Modifier.px(4))
        Column(Modifier.fillMaxWidth().cardStyle()) {
            rows.forEachIndexed { i, r -> if (i > 0) Divider(Modifier.padding(start = 16.dp)); r() }
        }
        if (footer != null) Muted(footer, A.type.small, Modifier.px(4))
    }
}
