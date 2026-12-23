package kmp.bootstrap.appkit.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import kmp.bootstrap.appkit.Language
import kmp.bootstrap.appkit.Msg
import kmp.bootstrap.appkit.SvgIcon
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * Small components named and shaped like shadcn (Card, Button, Input, Badge, Alert, Tabs…) on top of Material 3.
 * Every color comes from `A.colors` (shadcn tokens), so changing the theme changes everything. New component: write a @Composable here
 * that only reads `A.colors`/`A.type`, never hard-coded colors.
 */

/** Text with a theme style + color. The default color is `foreground`. */
@Composable
fun Txt(text: String, style: TextStyle = A.type.body, color: Color = A.colors.foreground, modifier: Modifier = Modifier, maxLines: Int = Int.MAX_VALUE) {
    Text(text = text, style = style, color = color, modifier = modifier, maxLines = maxLines)
}

@Composable
fun Muted(text: String, style: TextStyle = A.type.small, modifier: Modifier = Modifier) = Txt(text, style, A.colors.mutedForeground, modifier)

/** shadcn Card: `card` background, `border` outline, 14dp corners. `outline` changes the border color (e.g. by load level). */
@Composable
fun AppCard(
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(16.dp),
    outline: Color? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier = modifier.fillMaxWidth().clip(shape).background(A.colors.card)
            .border(BorderStroke(1.dp, outline ?: A.colors.border), shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(padding),
        content = content,
    )
}

/** Button variants, like the `variant` of a shadcn/Bootstrap Button. */
enum class ButtonVariant { Default, Secondary, Outline, Destructive, Ghost, Link }

/** Button sizes, like `size`: Sm 13sp · Md 14sp · Lg 16sp. */
enum class ButtonSize(val font: Int, val padH: Int, val padV: Int) { Sm(13, 12, 7), Md(14, 16, 11), Lg(16, 20, 14) }

@Composable
fun AppButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: ButtonVariant = ButtonVariant.Default,
    size: ButtonSize = ButtonSize.Md,
    enabled: Boolean = true,
    busy: Boolean = false,
    fullWidth: Boolean = false,
    icon: SvgIcon? = null,
    leading: (@Composable () -> Unit)? = null,
) {
    val c = A.colors
    val shape = RoundedCornerShape(10.dp)
    val bg = when (variant) { ButtonVariant.Default -> c.primary; ButtonVariant.Secondary -> c.secondary; else -> Color.Transparent }
    val fg = when (variant) {
        ButtonVariant.Default -> c.primaryForeground; ButtonVariant.Secondary -> c.secondaryForeground
        ButtonVariant.Destructive -> c.destructive; ButtonVariant.Link -> c.primary; else -> c.foreground
    }
    val line = when (variant) { ButtonVariant.Default -> c.primary; ButtonVariant.Destructive -> c.destructive; ButtonVariant.Outline -> c.border; else -> Color.Transparent }
    val alpha = if (enabled && !busy) 1f else 0.5f
    Row(
        (if (fullWidth) modifier.fillMaxWidth() else modifier).clip(shape).background(bg.copy(alpha = bg.alpha * alpha)).border(BorderStroke(1.dp, line.copy(alpha = line.alpha * alpha)), shape)
            .then(if (enabled && !busy) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = size.padH.dp, vertical = size.padV.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        if (busy) {
            CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp, color = fg)
            Box(Modifier.size(8.dp))
        } else if (icon != null) { AppIcon(icon, size = (size.font + 2).dp, color = fg.copy(alpha = alpha)); Box(Modifier.size(8.dp)) }
        else if (leading != null) { leading(); Box(Modifier.size(8.dp)) }
        Text(text, style = A.type.body.copy(fontSize = size.font.sp), color = fg.copy(alpha = alpha))
    }
}

/** shadcn Input with a label above. Numbers use `numeric = true` (numbers = mono). */
@Composable
fun AppField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    hint: String? = null,
    badge: String? = null,
    keyboard: KeyboardType = KeyboardType.Text,
    password: Boolean = false,
    numeric: Boolean = false,
    singleLine: Boolean = true,
    /** The field error (red border + message instead of [hint]); used with [FormState] through `AppField(label, field)`. */
    error: String? = null,
) {
    val c = A.colors
    val style = if (numeric) A.type.numeric else A.type.body
    var shown by remember { mutableStateOf(false) }   // password fields: a Show/Hide button to check what was typed
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Txt(label, A.type.small.copy(fontSize = 13.sp))
            if (badge != null) {
                Box(Modifier.size(8.dp))
                Txt(badge, A.type.tiny.copy(fontSize = 10.sp), c.mutedForeground, Modifier.clip(RoundedCornerShape(4.dp)).background(c.muted).padding(horizontal = 6.dp, vertical = 2.dp))
            }
        }
        OutlinedTextField(
            value = value, onValueChange = onChange, modifier = Modifier.fillMaxWidth(), singleLine = singleLine,
            textStyle = style.copy(color = c.foreground),
            placeholder = if (placeholder.isEmpty()) null else ({ Text(placeholder, color = c.mutedForeground, style = style) }),
            // Passwords, emails: no auto-capitalization / autocorrect (iOS capitalizes the first letter by default → wrong password).
            keyboardOptions = if (password || keyboard == KeyboardType.Email || keyboard == KeyboardType.Password || keyboard == KeyboardType.Uri)
                KeyboardOptions(keyboardType = if (password) KeyboardType.Password else keyboard, capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false)
            else KeyboardOptions(keyboardType = keyboard),
            visualTransformation = if (password && !shown) PasswordVisualTransformation() else VisualTransformation.None,
            trailingIcon = if (!password) null else ({
                Text(Language.text(if (shown) Msg.HidePassword else Msg.ShowPassword), style = A.type.small.copy(fontSize = 13.sp), color = c.mutedForeground,
                    modifier = Modifier.clickable(onClickLabel = Language.text(if (shown) Msg.HidePassword else Msg.ShowPassword)) { shown = !shown }.padding(horizontal = 12.dp, vertical = 8.dp))
            }),
            shape = RoundedCornerShape(10.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = if (error != null) c.destructive else c.ring, unfocusedBorderColor = if (error != null) c.destructive else c.input, focusedTextColor = c.foreground, unfocusedTextColor = c.foreground,
                cursorColor = c.ring, focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
            ),
        )
        if (error != null) Txt(error, A.type.small, c.destructive) else if (hint != null) Muted(hint)
    }
}

/**
 * shadcn Alert. `destructive = true` for errors, otherwise an informational message in the primary color.
 * [tone] picks another meaning (success, warning…); [title] adds a bold title line; [icon] puts an icon on the left.
 */
@Composable
fun AppAlert(message: String, modifier: Modifier = Modifier, destructive: Boolean = false, title: String? = null, tone: Tone? = null, icon: SvgIcon? = null) {
    val color = if (tone != null) toneColor(tone) else if (destructive) A.colors.destructive else A.colors.primary
    val shape = RoundedCornerShape(10.dp)
    Row(modifier.fillMaxWidth().clip(shape).background(color.copy(alpha = 0.12f)).border(BorderStroke(1.dp, color.copy(alpha = 0.6f)), shape).padding(12.dp)) {
        if (icon != null) { AppIcon(icon, size = 18.dp, color = color); Box(Modifier.size(10.dp)) }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (title != null) Txt(title, A.type.body.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold), color)
            Txt(message, A.type.body, color)
        }
    }
}

@Composable
fun Spinner(modifier: Modifier = Modifier, label: String? = null) {
    Row(modifier.padding(vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = A.colors.mutedForeground)
        if (label != null) { Box(Modifier.size(8.dp)); Muted(label, A.type.body) }
    }
}

/** shadcn Badge: a small rounded label. */
@Composable
fun Badge(text: String, modifier: Modifier = Modifier, color: Color = A.colors.mutedForeground) {
    Txt(text, A.type.tiny, color, modifier.clip(RoundedCornerShape(50)).border(BorderStroke(1.dp, A.colors.border), RoundedCornerShape(50)).padding(horizontal = 8.dp, vertical = 2.dp))
}

/** Pick one of a few options (shadcn Tabs / ToggleGroup). */
@Composable
fun <V> Segmented(options: List<Pair<V, String>>, selected: V, onSelect: (V) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val c = A.colors
    Row(modifier.clip(RoundedCornerShape(10.dp)).background(c.muted).padding(3.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        options.forEach { (value, label) ->
            val active = value == selected
            Txt(
                label, A.type.small.copy(fontSize = 13.sp), if (active) c.foreground else c.mutedForeground,
                Modifier.clip(RoundedCornerShape(8.dp)).background(if (active) c.background else Color.Transparent)
                    .then(if (enabled) Modifier.clickable { if (!active) onSelect(value) } else Modifier)
                    .padding(horizontal = 12.dp, vertical = 7.dp),
            )
        }
    }
}

/** A label + numeric value (mono) in a metrics grid. */
@Composable
fun Stat(label: String, value: String, modifier: Modifier = Modifier, big: Boolean = false, color: Color = A.colors.foreground) {
    Column(modifier) {
        Muted(label)
        Txt(value, if (big) A.type.numericLarge else A.type.numeric.copy(fontSize = 18.sp), if (big) A.colors.primary else color)
    }
}

/** Avatar: the image if there is one, otherwise initials. Loading the image is up to the app (the kit knows no API). */
@Composable
fun Avatar(name: String?, image: ImageBitmap? = null, size: Int = 32, modifier: Modifier = Modifier) {
    val c = A.colors
    Box(modifier.size(size.dp).clip(CircleShape).background(c.muted).border(BorderStroke(1.dp, c.border), CircleShape), contentAlignment = Alignment.Center) {
        if (image != null) Image(image, contentDescription = name, contentScale = ContentScale.Crop, modifier = Modifier.size(size.dp))
        else Txt(name?.trim()?.firstOrNull()?.uppercase() ?: "?", A.type.body.copy(fontSize = (size * 0.42f).sp), c.mutedForeground)
    }
}

/** Screen title + subtitle (text written by people, not numbers). */
@Composable
fun ScreenHeader(title: String, subtitle: String? = null) {
    Column(Modifier.padding(bottom = 16.dp)) {
        Txt(title, A.type.title)
        if (subtitle != null) Txt(subtitle, A.type.prose, A.colors.mutedForeground, Modifier.padding(top = 4.dp))
    }
}

@Composable
fun SectionTitle(text: String, trailing: String? = null) {
    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.Bottom) {
        Txt(text, A.type.section)
        if (trailing != null) { Box(Modifier.size(8.dp)); Muted(trailing, A.type.body) }
    }
}

@Composable
fun Gap(h: Int = 12) = Box(Modifier.height(h.dp))

/** Data loading state: loading / failed (with a retry button) / ready. For any screen that calls an API. */
sealed interface Loadable<out T> {
    data object Loading : Loadable<Nothing>
    data class Failed(val message: String) : Loadable<Nothing>
    data class Ready<T>(val value: T) : Loadable<T>
}

@Composable
fun <T> LoadableView(state: Loadable<T>, onRetry: (() -> Unit)? = null, loadingLabel: String = "…", retryLabel: String = "Retry", content: @Composable (T) -> Unit) {
    when (state) {
        Loadable.Loading -> Spinner(label = loadingLabel)
        is Loadable.Failed -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            AppAlert(state.message, destructive = true)
            if (onRetry != null) AppButton(retryLabel, onRetry, variant = ButtonVariant.Outline, size = ButtonSize.Sm)
        }
        is Loadable.Ready -> content(state.value)
    }
}
