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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kmp.bootstrap.appkit.Language
import kmp.bootstrap.appkit.Msg
import kmp.bootstrap.appkit.SvgIcon
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.plus

/*
 * Form (shadcn: Field, Form, Input Group, Textarea, Switch, Checkbox, Radio Group, Slider, Select, Combobox, Input OTP,
 * Calendar, Date Picker). Validation like react-hook-form + zod, without a library:
 *
 *     val form = rememberFormState()
 *     val email = form.field("email", required = true) { if ("@" !in it) "Invalid email" else null }
 *     AppField("Email", email)                              // shows the error after the user typed or pressed submit
 *     AppButton("Save", onClick = { form.submit { values -> save(values["email"]!!) } })
 */

// ---------- form state ----------

/** One field of a [FormState]: value, touched, error. */
@Stable
class FieldState internal constructor(val name: String, initial: String, private val required: Boolean, private val form: FormState, private val rule: ((String) -> String?)?) {
    var value by mutableStateOf(initial)
        private set
    /** Typed at least once: errors show from now on (or after submit), never right when the screen opens. */
    var touched by mutableStateOf(false)
        private set

    fun onChange(v: String) { value = v; touched = true }
    fun set(v: String) { value = v }

    /** The error of the current value, touched or not. */
    fun check(): String? = if (required && value.isBlank()) Language.text(Msg.UiRequired) else rule?.invoke(value)

    /** The error to SHOW: only once touched or submitted. */
    val error: String? get() = if (touched || form.submitted) check() else null
}

/** The whole form state. Create with [rememberFormState]; declare fields with [field] (calling it again on recomposition returns the same field). */
@Stable
class FormState {
    private val fields = mutableStateMapOf<String, FieldState>()
    var submitted by mutableStateOf(false)
        private set

    fun field(name: String, initial: String = "", required: Boolean = false, rule: ((String) -> String?)? = null): FieldState =
        fields.getOrPut(name) { FieldState(name, initial, required, this, rule) }

    val values: Map<String, String> get() = fields.mapValues { it.value.value }
    val errors: Map<String, String> get() = fields.mapNotNull { (k, f) -> f.check()?.let { k to it } }.toMap()
    val isValid: Boolean get() = errors.isEmpty()

    /** Submit: marks as submitted (every error shows); if valid calls [onValid] with the values. Returns whether it is valid. */
    fun submit(onValid: (Map<String, String>) -> Unit): Boolean {
        submitted = true
        if (!isValid) return false
        onValid(values)
        return true
    }

    /** Resets the error state (after saving), keeping the values. */
    fun resetErrors() { submitted = false }
}

@Composable fun rememberFormState(): FormState = remember { FormState() }

/** [AppField] bound to one form field: value, error, typing events. */
@Composable
fun AppField(label: String, field: FieldState, modifier: Modifier = Modifier, placeholder: String = "", hint: String? = null,
             keyboard: KeyboardType = KeyboardType.Text, password: Boolean = false, numeric: Boolean = false) =
    AppField(label, field.value, field::onChange, modifier, placeholder, hint, keyboard = keyboard, password = password, numeric = numeric, error = field.error)

/** shadcn Field: a label (with * when required), any content, hint and error below. Wrap any control that is not a text field. */
@Composable
fun FormField(label: String, modifier: Modifier = Modifier, hint: String? = null, error: String? = null, required: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row {
            Txt(label, A.type.small.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium))
            if (required) Txt(" *", A.type.small.copy(fontSize = 13.sp), A.colors.destructive)
        }
        content()
        if (error != null) Txt(error, A.type.small, A.colors.destructive) else if (hint != null) Muted(hint)
    }
}

// ---------- text fields ----------

/**
 * shadcn Input Group: an input with an icon/prefix on the left, a suffix/button on the right, a quick clear button.
 * [onSubmit] runs on the keyboard's Enter/Search key.
 */
@Composable
fun InputGroup(
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    icon: SvgIcon? = null,
    prefix: String? = null,
    suffix: String? = null,
    clearable: Boolean = false,
    keyboard: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Default,
    onSubmit: (() -> Unit)? = null,
    error: Boolean = false,
    enabled: Boolean = true,
    numeric: Boolean = false,
    label: String? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val c = A.colors
    val style = (if (numeric) A.type.numeric else A.type.body).copy(color = c.foreground)
    val shape = RoundedCornerShape(10.dp)
    val noAuto = keyboard == KeyboardType.Email || keyboard == KeyboardType.Password || keyboard == KeyboardType.Uri
    BasicTextField(
        value = value, onValueChange = onChange, enabled = enabled, singleLine = true, textStyle = style, cursorBrush = SolidColor(c.ring),
        keyboardOptions = KeyboardOptions(keyboardType = keyboard, imeAction = imeAction,
            capitalization = if (noAuto) KeyboardCapitalization.None else KeyboardCapitalization.Sentences, autoCorrectEnabled = !noAuto),
        keyboardActions = KeyboardActions(onAny = { onSubmit?.invoke() }),
        modifier = modifier.fillMaxWidth().then(if (label != null) Modifier.semantics { contentDescription = label } else Modifier),
        decorationBox = { inner ->
            Row(
                Modifier.fillMaxWidth().clip(shape).border(BorderStroke(1.dp, if (error) c.destructive else c.input), shape)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (icon != null) { AppIcon(icon, size = 18.dp, color = c.mutedForeground); Box(Modifier.size(8.dp)) }
                if (prefix != null) { Txt(prefix, style, c.mutedForeground); Box(Modifier.size(4.dp)) }
                Box(Modifier.weight(1f)) {
                    if (value.isEmpty() && placeholder.isNotEmpty()) Txt(placeholder, style, c.mutedForeground, maxLines = 1)
                    inner()
                }
                if (suffix != null) { Box(Modifier.size(4.dp)); Txt(suffix, style, c.mutedForeground) }
                if (clearable && value.isNotEmpty() && enabled) {
                    Box(Modifier.size(6.dp))
                    AppIconButton(AppIcons.X, Language.text(Msg.UiClear), { onChange("") }, size = 24.dp)
                }
                if (trailing != null) { Box(Modifier.size(6.dp)); trailing() }
            }
        },
    )
}

/** shadcn Textarea: multi-line, grows from [minLines], counts characters with [maxLength] (cuts past the limit). */
@Composable
fun Textarea(
    label: String?,
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    minLines: Int = 3,
    maxLength: Int? = null,
    hint: String? = null,
    error: String? = null,
    enabled: Boolean = true,
) {
    val c = A.colors
    val shape = RoundedCornerShape(10.dp)
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (label != null) Txt(label, A.type.small.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium))
        BasicTextField(
            value = value, onValueChange = { onChange(if (maxLength != null) it.take(maxLength) else it) }, enabled = enabled, minLines = minLines,
            textStyle = A.type.body.copy(color = c.foreground), cursorBrush = SolidColor(c.ring),
            modifier = Modifier.fillMaxWidth().then(if (label != null) Modifier.semantics { contentDescription = label } else Modifier),
            decorationBox = { inner ->
                Box(Modifier.fillMaxWidth().clip(shape).border(BorderStroke(1.dp, if (error != null) c.destructive else c.input), shape).padding(12.dp)) {
                    if (value.isEmpty() && placeholder.isNotEmpty()) Txt(placeholder, A.type.body, c.mutedForeground)
                    inner()
                }
            },
        )
        Row(Modifier.fillMaxWidth()) {
            Box(Modifier.weight(1f)) { if (error != null) Txt(error, A.type.small, c.destructive) else if (hint != null) Muted(hint) }
            if (maxLength != null) Txt("${value.length}/$maxLength", A.type.small, if (value.length >= maxLength) c.destructive else c.mutedForeground)
        }
    }
}

// ---------- choices ----------

/** shadcn Switch. [label] is the accessibility label when the switch stands alone (inside a [SettingsRow] the row has the text). */
@Composable
fun AppSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, label: String? = null) {
    val c = A.colors
    Switch(
        checked = checked, onCheckedChange = onCheckedChange, enabled = enabled,
        modifier = modifier.then(if (label != null) Modifier.semantics { contentDescription = label } else Modifier),
        colors = SwitchDefaults.colors(
            checkedThumbColor = c.primaryForeground, checkedTrackColor = c.primary, checkedBorderColor = c.primary,
            uncheckedThumbColor = c.background, uncheckedTrackColor = c.input, uncheckedBorderColor = c.input,
        ),
    )
}

/** A switch with a label and description; tapping the whole row toggles too. */
@Composable
fun SwitchField(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: Modifier = Modifier, description: String? = null, enabled: Boolean = true) {
    Row(modifier.fillMaxWidth().clickable(enabled = enabled, role = Role.Switch) { onCheckedChange(!checked) }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Txt(label, A.type.body); if (description != null) Muted(description) }
        AppSwitch(checked, onCheckedChange, enabled = enabled, label = label)
    }
}

/** shadcn Checkbox with a label. [checked] = null is "partly checked" (e.g. some items of a list selected). */
@Composable
fun AppCheckbox(checked: Boolean?, onCheckedChange: (Boolean) -> Unit, label: String, modifier: Modifier = Modifier, description: String? = null, enabled: Boolean = true) {
    val c = A.colors
    val colors = CheckboxDefaults.colors(checkedColor = c.primary, uncheckedColor = c.input, checkmarkColor = c.primaryForeground)
    Row(modifier.fillMaxWidth().clickable(enabled = enabled, role = Role.Checkbox) { onCheckedChange(checked != true) }, verticalAlignment = Alignment.CenterVertically) {
        if (checked == null) TriStateCheckbox(ToggleableState.Indeterminate, onClick = { onCheckedChange(true) }, enabled = enabled, colors = colors)
        else Checkbox(checked, onCheckedChange, enabled = enabled, colors = colors)
        Column(Modifier.weight(1f)) { Txt(label, A.type.body); if (description != null) Muted(description) }
    }
}

/** One option of a [RadioGroup] / [Select] / [Combobox]. */
data class Option<V>(val value: V, val label: String, val description: String? = null, val enabled: Boolean = true)

/** shadcn Radio Group: pick exactly one. */
@Composable
fun <V> RadioGroup(options: List<Option<V>>, selected: V?, onSelect: (V) -> Unit, modifier: Modifier = Modifier) {
    val c = A.colors
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        options.forEach { o ->
            Row(Modifier.fillMaxWidth().clickable(enabled = o.enabled, role = Role.RadioButton) { onSelect(o.value) }, verticalAlignment = Alignment.CenterVertically) {
                RadioButton(o.value == selected, onClick = { onSelect(o.value) }, enabled = o.enabled, colors = RadioButtonDefaults.colors(selectedColor = c.primary, unselectedColor = c.input))
                Column(Modifier.weight(1f)) {
                    Txt(o.label, A.type.body, if (o.enabled) c.foreground else c.mutedForeground)
                    if (o.description != null) Muted(o.description)
                }
            }
        }
    }
}

/** shadcn Slider. [valueText] shows the value right of the label (e.g. "70%"). [steps] = number of stops in between (0 = continuous). */
@Composable
fun AppSlider(value: Float, onChange: (Float) -> Unit, modifier: Modifier = Modifier, label: String? = null, valueText: String? = null,
              range: ClosedFloatingPointRange<Float> = 0f..1f, steps: Int = 0, enabled: Boolean = true) {
    val c = A.colors
    Column(modifier.fillMaxWidth()) {
        if (label != null || valueText != null) Row(Modifier.fillMaxWidth()) {
            if (label != null) Txt(label, A.type.small.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium), modifier = Modifier.weight(1f))
            if (valueText != null) Txt(valueText, A.type.numeric.copy(fontSize = 13.sp), c.mutedForeground)
        }
        Slider(value, onChange, enabled = enabled, valueRange = range, steps = steps,
            modifier = if (label != null) Modifier.semantics { contentDescription = label } else Modifier,
            colors = SliderDefaults.colors(thumbColor = c.primary, activeTrackColor = c.primary, inactiveTrackColor = c.muted,
                activeTickColor = c.primaryForeground, inactiveTickColor = c.mutedForeground))
    }
}

/** A two-thumb slider (a value range). */
@Composable
fun AppRangeSlider(value: ClosedFloatingPointRange<Float>, onChange: (ClosedFloatingPointRange<Float>) -> Unit, modifier: Modifier = Modifier,
                   label: String? = null, valueText: String? = null, range: ClosedFloatingPointRange<Float> = 0f..1f, steps: Int = 0, enabled: Boolean = true) {
    val c = A.colors
    Column(modifier.fillMaxWidth()) {
        if (label != null || valueText != null) Row(Modifier.fillMaxWidth()) {
            if (label != null) Txt(label, A.type.small.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium), modifier = Modifier.weight(1f))
            if (valueText != null) Txt(valueText, A.type.numeric.copy(fontSize = 13.sp), c.mutedForeground)
        }
        RangeSlider(value, onChange, enabled = enabled, valueRange = range, steps = steps,
            colors = SliderDefaults.colors(thumbColor = c.primary, activeTrackColor = c.primary, inactiveTrackColor = c.muted))
    }
}

/** A tappable box that looks like an input, used to open lists/calendars (Select, Combobox, Date Picker). */
@Composable
internal fun PickerTrigger(text: String?, placeholder: String, onClick: () -> Unit, modifier: Modifier, enabled: Boolean, icon: SvgIcon = AppIcons.ChevronDown, error: Boolean = false, label: String? = null) {
    val c = A.colors
    val shape = RoundedCornerShape(10.dp)
    Row(
        modifier.fillMaxWidth().clip(shape).border(BorderStroke(1.dp, if (error) c.destructive else c.input), shape)
            .clickable(enabled = enabled, role = Role.DropdownList, onClickLabel = label ?: placeholder, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Txt(text ?: placeholder, A.type.body, if (text == null) c.mutedForeground else c.foreground.copy(alpha = if (enabled) 1f else 0.5f), Modifier.weight(1f), maxLines = 1)
        AppIcon(icon, size = 16.dp, color = c.mutedForeground)
    }
}

/** shadcn Select: pick one of a short list (a menu right under the box). For long/searchable lists use [Combobox]. */
@Composable
fun <V> Select(options: List<Option<V>>, selected: V?, onSelect: (V) -> Unit, modifier: Modifier = Modifier,
               placeholder: String = Language.text(Msg.UiSelect), enabled: Boolean = true, error: Boolean = false) {
    var open by remember { mutableStateOf(false) }
    val c = A.colors
    Box(modifier.fillMaxWidth()) {
        PickerTrigger(options.firstOrNull { it.value == selected }?.label, placeholder, { open = true }, Modifier, enabled, error = error)
        DropdownMenu(open, onDismissRequest = { open = false }, containerColor = c.popover, modifier = Modifier.widthIn(min = 200.dp)) {
            options.forEach { o ->
                DropdownMenuItem(
                    text = { Column { Txt(o.label, A.type.body, c.popoverForeground); if (o.description != null) Muted(o.description) } },
                    onClick = { open = false; onSelect(o.value) }, enabled = o.enabled,
                    trailingIcon = if (o.value == selected) ({ AppIcon(AppIcons.Check, size = 16.dp, color = c.primary) }) else null,
                )
            }
        }
    }
}

/** shadcn Combobox: pick from a long list with a search box (opens in a [Sheet]). Search ignores case and accents. */
@Composable
fun <V> Combobox(options: List<Option<V>>, selected: V?, onSelect: (V) -> Unit, modifier: Modifier = Modifier, title: String? = null,
                 placeholder: String = Language.text(Msg.UiSelect), enabled: Boolean = true, error: Boolean = false) {
    var open by remember { mutableStateOf(false) }
    PickerTrigger(options.firstOrNull { it.value == selected }?.label, placeholder, { open = true }, modifier, enabled, error = error)
    Sheet(open, onDismiss = { open = false }, title = title ?: placeholder) {
        SearchList(options, label = { it.label }, onSelect = { open = false; onSelect(it.value) }, selected = { it.value == selected }, description = { it.description })
    }
}

// ---------- multi-box code (shadcn Input OTP) ----------

/** Keeps the valid characters of a code, at most [length] (pasting "12 34-56" → "123456"). [upper] uppercases letters. */
fun cleanCode(raw: String, length: Int, allowed: (Char) -> Boolean = Char::isDigit, upper: Boolean = true): String =
    raw.map { if (upper) it.uppercaseChar() else it }.filter(allowed).take(length).joinToString("")

/**
 * A code input split into boxes (pairing codes, password reset codes). Pasting a whole code works; typing [length] characters calls [onComplete].
 * [allowed] accepts digits only by default; for letters+digits: `allowed = { it.isLetterOrDigit() }`.
 */
@Composable
fun CodeInput(value: String, onChange: (String) -> Unit, length: Int = 6, modifier: Modifier = Modifier, allowed: (Char) -> Boolean = Char::isDigit,
              onComplete: ((String) -> Unit)? = null, error: Boolean = false, enabled: Boolean = true, label: String? = null) {
    val c = A.colors
    val isDigits = remember(allowed) { "0123456789".all(allowed) && !"ABCZ".any(allowed) }
    BasicTextField(
        value = TextFieldValue(value, TextRange(value.length)),
        onValueChange = { tf ->
            val v = cleanCode(tf.text, length, allowed)
            if (v != value) { onChange(v); if (v.length == length) onComplete?.invoke(v) }
        },
        enabled = enabled, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = if (isDigits) KeyboardType.NumberPassword else KeyboardType.Ascii,
            capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false, imeAction = ImeAction.Done),
        cursorBrush = SolidColor(Color.Transparent), textStyle = A.type.body.copy(color = Color.Transparent),
        modifier = modifier.then(if (label != null) Modifier.semantics { contentDescription = label } else Modifier),
        decorationBox = { inner ->
            Box {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    repeat(length) { i ->
                        val ch = value.getOrNull(i)
                        val active = enabled && i == value.length.coerceAtMost(length - 1) && value.length < length
                        val shape = RoundedCornerShape(10.dp)
                        Box(
                            Modifier.size(width = 44.dp, height = 52.dp).clip(shape)
                                .border(BorderStroke(if (active) 2.dp else 1.dp, when { error -> c.destructive; active -> c.ring; else -> c.input }), shape),
                            contentAlignment = Alignment.Center,
                        ) { Txt(ch?.toString() ?: "", A.type.numericLarge.copy(fontSize = 22.sp, textAlign = TextAlign.Center)) }
                    }
                }
                Box(Modifier.size(1.dp)) { inner() }   // the real (invisible) text field so the keyboard and paste work
            }
        },
    )
}

// ---------- calendar (shadcn Calendar, Date Picker) ----------

/** A date range [start]..[end] (end = null when only the start is picked). */
data class DateRange(val start: LocalDate, val end: LocalDate? = null) {
    operator fun contains(d: LocalDate): Boolean = if (end == null) d == start else d in start..end
}

/** Range selection with two taps: the first is the start, the second the end (tapping before the start restarts from there). */
fun nextRange(current: DateRange?, tapped: LocalDate): DateRange = when {
    current == null || current.end != null -> DateRange(tapped)
    tapped < current.start -> DateRange(tapped)
    else -> DateRange(current.start, tapped)
}

/** Days in a month. */
fun daysInMonth(year: Int, month: Int): Int = LocalDate(year, month, 1).plus(1, DateTimeUnit.MONTH).minus(1, DateTimeUnit.DAY).dayOfMonth

/** The cells of a month grid, weeks starting on Monday; empty cells (null) at the start and end fill whole weeks. */
fun monthCells(year: Int, month: Int): List<LocalDate?> {
    val first = LocalDate(year, month, 1)
    val lead = first.dayOfWeek.isoDayNumber - 1
    val days = (1..daysInMonth(year, month)).map { LocalDate(year, month, it) }
    val cells = List(lead) { null } + days
    return cells + List((7 - cells.size % 7) % 7) { null }
}

/** "Tháng 12, 2026" / "December 2026" / "2026年12月" in the current language. */
fun monthTitle(year: Int, month: Int): String =
    Language.text(Msg.UiMonthYear).replace("{month}", Language.text(MONTHS[month - 1])).replace("{year}", year.toString())

private val MONTHS = listOf(Msg.UiMonth1, Msg.UiMonth2, Msg.UiMonth3, Msg.UiMonth4, Msg.UiMonth5, Msg.UiMonth6, Msg.UiMonth7, Msg.UiMonth8, Msg.UiMonth9, Msg.UiMonth10, Msg.UiMonth11, Msg.UiMonth12)
private val WEEKDAYS = listOf(Msg.UiMon, Msg.UiTue, Msg.UiWed, Msg.UiThu, Msg.UiFri, Msg.UiSat, Msg.UiSun)

/**
 * shadcn Calendar: a month grid with previous/next buttons. Pick one day ([selected]/[onSelect]) or a range ([range]/[onRangeChange]).
 * [marked] draws a dot under days (e.g. days with events). Days outside [min]..[max] cannot be tapped.
 */
@Composable
fun Calendar(
    today: LocalDate,
    modifier: Modifier = Modifier,
    selected: LocalDate? = null,
    onSelect: ((LocalDate) -> Unit)? = null,
    range: DateRange? = null,
    onRangeChange: ((DateRange) -> Unit)? = null,
    marked: Set<LocalDate> = emptySet(),
    min: LocalDate? = null,
    max: LocalDate? = null,
    initialMonth: LocalDate = selected ?: range?.start ?: today,
) {
    val c = A.colors
    var shown by remember { mutableStateOf(LocalDate(initialMonth.year, initialMonth.monthNumber, 1)) }
    Column(modifier.widthIn(max = 380.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppIconButton(AppIcons.ChevronLeft, Language.text(Msg.UiPrevious), { shown = shown.minus(1, DateTimeUnit.MONTH) }, size = 32.dp, variant = ButtonVariant.Outline)
            Txt(monthTitle(shown.year, shown.monthNumber), A.type.section.copy(textAlign = TextAlign.Center), modifier = Modifier.weight(1f))
            AppIconButton(AppIcons.ChevronRight, Language.text(Msg.UiNext), { shown = shown.plus(1, DateTimeUnit.MONTH) }, size = 32.dp, variant = ButtonVariant.Outline)
        }
        Row(Modifier.fillMaxWidth()) {
            WEEKDAYS.forEach { Txt(Language.text(it), A.type.small.copy(textAlign = TextAlign.Center), c.mutedForeground, Modifier.weight(1f)) }
        }
        monthCells(shown.year, shown.monthNumber).chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth()) {
                week.forEach { d ->
                    Box(Modifier.weight(1f).height(40.dp), contentAlignment = Alignment.Center) {
                        if (d != null) {
                            val allowed = (min == null || d >= min) && (max == null || d <= max)
                            val chosen = d == selected || (range != null && d in range)
                            val edge = range != null && (d == range.start || d == range.end)
                            val bg = when { d == selected || edge -> c.primary; chosen -> c.muted; else -> Color.Transparent }
                            val fg = when { d == selected || edge -> c.primaryForeground; !allowed -> c.mutedForeground.copy(alpha = 0.4f); else -> c.foreground }
                            Column(
                                Modifier.size(38.dp).clip(RoundedCornerShape(8.dp)).background(bg)
                                    .then(if (d == today && !chosen) Modifier.border(BorderStroke(1.dp, c.ring), RoundedCornerShape(8.dp)) else Modifier)
                                    .clickable(enabled = allowed) {
                                        onSelect?.invoke(d)
                                        if (onRangeChange != null) onRangeChange(nextRange(range, d))
                                    },
                                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                            ) {
                                Txt(d.dayOfMonth.toString(), A.type.body, fg)
                                if (d in marked) Box(Modifier.size(4.dp).clip(CircleShape).background(if (d == selected || edge) c.primaryForeground else c.primary))
                            }
                        }
                    }
                }
            }
        }
    }
}

/** shadcn Date Picker: a box showing the picked date, tap to open a calendar in a [Sheet]; closes after picking. [format] changes how dates show. */
@Composable
fun DatePicker(
    value: LocalDate?,
    onChange: (LocalDate) -> Unit,
    today: LocalDate,
    modifier: Modifier = Modifier,
    placeholder: String = Language.text(Msg.UiSelect),
    title: String? = null,
    min: LocalDate? = null,
    max: LocalDate? = null,
    enabled: Boolean = true,
    format: (LocalDate) -> String = { "${it.dayOfMonth.toString().padStart(2, '0')}/${it.monthNumber.toString().padStart(2, '0')}/${it.year}" },
) {
    var open by remember { mutableStateOf(false) }
    PickerTrigger(value?.let(format), placeholder, { open = true }, modifier, enabled, icon = AppIcons.Calendar)
    Sheet(open, onDismiss = { open = false }, title = title) {
        Calendar(today, selected = value, onSelect = { open = false; onChange(it) }, min = min, max = max, modifier = Modifier.fillMaxWidth())
    }
}
