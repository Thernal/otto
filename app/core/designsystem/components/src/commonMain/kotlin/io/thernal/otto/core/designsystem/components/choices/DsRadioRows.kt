package io.thernal.otto.core.designsystem.components.choices

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import io.thernal.otto.core.designsystem.components.density.DsDensity
import io.thernal.otto.core.designsystem.foundation.theme.DsAccentsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/** One of a few, chosen inside a sheet or a page: [DsChoices]' rows without the rising panel. */
@Composable
fun DsRadioRows(
    description: String,
    choices: ImmutableList<DsChoice>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    density: DsDensity = DsDensity.Touch,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .selectableGroup()
            .semantics { contentDescription = description },
        verticalArrangement = Arrangement.spacedBy(DsTheme.space.space2),
    ) {
        choices.forEachIndexed { index, choice ->
            ChoiceRow(
                choice = choice,
                isSelected = index == selected,
                pickLabel = "",
                onClick = { onSelect(index) },
                density = density,
            )
        }
    }
}

@DsAccentsPreview
@Composable
private fun Preview() {
    DsRadioRows(
        description = "Its 2 agents",
        choices = persistentListOf(
            DsChoice(text = "Keep them running", detail = "They report to Otto"),
            DsChoice(text = "Close them too", detail = "Branches stay"),
        ),
        selected = 0,
        onSelect = {},
    )
}
