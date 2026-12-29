package kmp.bootstrap.appkit.hig

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/*
 * Picking one of several options: a horizontally scrolling chip row (like the filter bar of the App Store), and `HigChoice`,
 * which uses the iOS segmented control when the options fit in one row and falls back to wrapping chips when they do not.
 */

/** One chip: a capsule, the selected one filled with the label color (inverted text), the others in the fill color. */
@Composable
private fun Chip(label: String, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val c = H.colors
    val bg = if (selected) c.label else c.tertiaryFill
    HigText(
        label,
        Modifier.clip(HigShapes.capsule).background(bg)
            .selectable(selected, enabled = enabled, role = Role.Tab, onClick = onClick)
            .alpha(if (enabled) 1f else 0.4f)
            .padding(horizontal = 14.dp, vertical = 7.dp),
        style = H.type.subheadline.copy(fontWeight = FontWeight.SemiBold),
        color = if (selected) readableOn(c.label) else c.label,
        maxLines = 1,
    )
}

/**
 * A single row of chips that scrolls sideways when it is wider than the screen — for many sections (the tabs of a detail
 * screen) where a segmented control would squeeze the labels. Labels come from the app's Language/Msg.
 */
@Composable
fun <T> HigChipRow(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Row(modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (value, label) -> Chip(label, value == selected, enabled) { if (value != selected) onSelect(value) } }
    }
}

/**
 * One choice among a few options, shaped by what fits: 2–4 short labels → [HigSegmentedControl]; more options or long labels →
 * chips that wrap onto the next line (a segmented control would cut the text). The rule is [HigLogic.segmentedFits].
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> HigChoice(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val labels = options.map { it.second }
    val index = options.indexOfFirst { it.first == selected }
    if (index >= 0 && HigLogic.segmentedFits(labels)) {
        HigSegmentedControl(labels, index, { onSelect(options[it].first) }, modifier.fillMaxWidth(), enabled = enabled)
        return
    }
    FlowRow(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (value, label) -> Chip(label, value == selected, enabled) { if (value != selected) onSelect(value) } }
    }
}
