package io.thernal.otto.core.designsystem.components.choices

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.PreviewParameter
import io.thernal.otto.core.designsystem.components.choices.preview.DsChoicesPreview
import io.thernal.otto.core.designsystem.components.choices.preview.DsChoicesPreviewProvider
import io.thernal.otto.core.designsystem.components.density.DsDensity
import io.thernal.otto.core.designsystem.components.modifier.risingPanel
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsAccentsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import kotlinx.collections.immutable.ImmutableList

/**
 * The choices that rise above the input, one per row with a radio mark, never numbered. They are not a modal sheet:
 * the thread and the input stay in use, since typing an answer is one more way to answer. [question] names the group;
 * with [escapeLabel] it is also written at the head beside that key. [selected] is the chosen row, Otto's pick marked
 * with [pickLabel]; [hint] is a pointer's line of keys. A long list scrolls.
 */
@Composable
fun DsChoices(
    question: String,
    choices: ImmutableList<DsChoice>,
    selected: Int?,
    pickLabel: String,
    callbacks: DsChoicesCallbacks,
    modifier: Modifier = Modifier,
    escapeLabel: String? = null,
    hint: String? = null,
    density: DsDensity = DsDensity.Touch,
) {
    val space = DsTheme.space

    Column(
        modifier = modifier
            .fillMaxWidth()
            .risingPanel()
            .heightIn(max = DsTheme.size.sheetMax)
            .verticalScroll(rememberScrollState())
            .padding(start = space.space8, top = space.space12, end = space.space8, bottom = space.space4)
            .selectableGroup()
            .semantics { contentDescription = question },
        verticalArrangement = Arrangement.spacedBy(space.space2),
    ) {
        if (escapeLabel != null) {
            ChoicesHead(question = question, escapeLabel = escapeLabel, onEscape = callbacks.onEscape)
        }
        choices.forEachIndexed { index, choice ->
            ChoiceRow(
                choice = choice,
                isSelected = index == selected,
                pickLabel = pickLabel,
                onClick = { callbacks.onSelect(index) },
                density = density,
            )
        }
        if (hint != null) {
            DsText(
                text = hint,
                modifier = Modifier.padding(horizontal = space.space12, vertical = space.space4),
                style = DsTheme.typography.caption,
                color = DsTheme.colors.content02,
            )
        }
    }
}

@DsAccentsPreview
@Composable
private fun Preview(@PreviewParameter(DsChoicesPreviewProvider::class) preview: DsChoicesPreview) {
    DsChoices(
        question = preview.question,
        choices = preview.choices,
        selected = preview.selected,
        pickLabel = "Otto",
        callbacks = DsChoicesCallbacks(onSelect = {}),
        escapeLabel = preview.escapeLabel,
        hint = preview.hint,
        density = preview.density,
    )
}
