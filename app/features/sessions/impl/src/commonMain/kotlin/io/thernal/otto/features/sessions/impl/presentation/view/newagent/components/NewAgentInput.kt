package io.thernal.otto.features.sessions.impl.presentation.view.newagent.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import otto.features.sessions.impl.generated.resources.Res
import otto.features.sessions.impl.generated.resources.new_agent_message
import otto.features.sessions.impl.generated.resources.new_agent_start
import otto.features.sessions.impl.generated.resources.new_agent_starting
import io.thernal.otto.core.designsystem.components.button.DsButton
import io.thernal.otto.core.designsystem.components.field.DsTextField
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import org.jetbrains.compose.resources.stringResource

/** The first message, which may stay empty, and Start. */
@Composable
internal fun NewAgentInput(
    state: State<NewAgentInputState>,
    onDraft: (String) -> Unit,
    onStart: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val input = state.value
    val draft = remember(state) { derivedStateOf { state.value.draft } }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = DsTheme.space.gutter, vertical = DsTheme.space.space8),
        horizontalArrangement = Arrangement.spacedBy(DsTheme.space.space8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DsTextField(
            text = draft,
            onChange = onDraft,
            modifier = Modifier.weight(1f),
            placeholder = stringResource(Res.string.new_agent_message),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            maxLines = DRAFT_LINES,
        )
        DsButton(onClick = onStart, enabled = input.canStart) {
            DsText(
                text = stringResource(
                    if (input.isStarting) {
                        Res.string.new_agent_starting
                    } else {
                        Res.string.new_agent_start
                    },
                ),
            )
        }
    }
}

private const val DRAFT_LINES = 4

@DsPreview
@Composable
private fun Preview() {
    NewAgentInput(
        state = rememberUpdatedState(NewAgentInputState(draft = "", canStart = true, isStarting = false)),
        onDraft = {},
        onStart = {},
    )
}
