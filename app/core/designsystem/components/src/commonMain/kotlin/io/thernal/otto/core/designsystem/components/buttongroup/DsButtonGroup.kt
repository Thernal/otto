package io.thernal.otto.core.designsystem.components.buttongroup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview

/**
 * One choice of a few, as Material Expressive's connected button group: the buttons touch, the chosen one is round.
 * [selected] is the index of the chosen label.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun DsButtonGroup(
    labels: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth().semantics { role = Role.RadioButton },
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    ) {
        labels.forEachIndexed { index, label ->
            ToggleButton(
                checked = index == selected,
                onCheckedChange = { onSelect(index) },
                modifier = Modifier.weight(1f),
                shapes = when (index) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    labels.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
            ) {
                // The toggle's own content colour: light on the chosen one's fill, ink on the others.
                DsText(text = label, color = LocalContentColor.current)
            }
        }
    }
}

@DsPreview
@Composable
private fun Preview() {
    DsButtonGroup(labels = listOf("System", "Light", "Dark"), selected = 1, onSelect = {})
}
