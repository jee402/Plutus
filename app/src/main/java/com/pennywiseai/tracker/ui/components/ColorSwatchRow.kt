package com.pennywiseai.tracker.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.Spacing
import com.pennywiseai.tracker.ui.theme.bestInk

/** Preset palette shared by categories and budgets. */
val PRESET_COLORS = listOf(
    "#E53935", "#D81B60", "#8E24AA", "#5E35B1",
    "#3949AB", "#1E88E5", "#039BE5", "#00ACC1",
    "#00897B", "#43A047", "#7CB342", "#C0CA33",
    "#FDD835", "#FFB300", "#FB8C00", "#F4511E",
    "#6D4C41", "#757575", "#546E7A", "#1565C0"
)

val PLUTUS_CATEGORY_COLORS = (PRESET_COLORS + listOf(
    "#7894DD", "#ACC6FF", "#6AADE1", "#78C5E8", "#5393C7", "#8499B9", "#507BAE", "#B4D5EA",
    "#5BAF86", "#86C6A7", "#B4D49A", "#569E9C", "#79C5B9", "#A7CF86", "#C1DFB5", "#7D9F80",
    "#C98273", "#F09A9A", "#D98B7A", "#E7AD73", "#E5C07B", "#D5CF85", "#BFA184", "#F2D6A2",
    "#9D91D7", "#BDB2F1", "#C69BD8", "#E8A2C0", "#CE83AC", "#B283CB", "#D5B9E0", "#E8BED9",
    "#767D8B", "#A3A8B4", "#BCC1CB", "#D5D7DD", "#928C83", "#B0A597", "#C9C5B9", "#ECE9E3",
    "#A5D6A7", "#C4B5FD", "#7DD3BF", "#A6D9F7", "#D4A6FF", "#F4ADBA", "#F1C38B", "#8298A8"
)).distinct()

/** `"#RRGGBB"` → [Color], or [fallback] when the string is malformed. */
fun String.toColorOr(fallback: Color): Color =
    runCatching { Color(android.graphics.Color.parseColor(this)) }.getOrDefault(fallback)

/**
 * A grid of [PRESET_COLORS] circles that fills the width: as many columns as
 * fit, spread evenly, so no ragged gap is left on one side. The selected one
 * carries a check. A stored color outside the palette (e.g. smart-default
 * budgets) is appended so it still shows as selected.
 */
@Composable
fun ColorSwatchRow(
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    palette: List<String> = PRESET_COLORS
) {
    val colors = if (selected in palette || selected.isBlank()) palette else palette + selected
    BoxWithConstraints(modifier) {
        val cell = Dimensions.Component.minTouchTarget
        val columns = ((maxWidth + Spacing.xs) / (cell + Spacing.xs)).toInt().coerceIn(1, colors.size)
        Column(
            modifier = Modifier.fillMaxWidth().selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            colors.chunked(columns).forEach { row ->
                Row(Modifier.fillMaxWidth()) {
                    row.forEach { colorHex ->
                        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                            Swatch(colorHex, selected == colorHex, onSelect)
                        }
                    }
                    // Keep the last row on the same columns as the rest.
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun Swatch(colorHex: String, isSelected: Boolean, onSelect: (String) -> Unit) {
    val color = colorHex.toColorOr(MaterialTheme.colorScheme.primary)
    // 48dp hit area around a 36dp visual circle.
    Box(
        modifier = Modifier
            .size(Dimensions.Component.minTouchTarget)
            .clip(CircleShape)
            .selectable(selected = isSelected, role = Role.RadioButton, onClick = { onSelect(colorHex) }),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(color)
                .then(
                    if (isSelected) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                    else Modifier
                ),
            contentAlignment = Alignment.Center
        ) {
            if (isSelected) {
                Icon(
                    Icons.Default.Check,
                    contentDescription = stringResource(R.string.color_swatch_selected),
                    tint = color.bestInk(),
                    modifier = Modifier.size(Dimensions.Icon.small)
                )
            }
        }
    }
}
