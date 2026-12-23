package io.thernal.otto.features.sessions.impl.presentation.view.newagent.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import io.thernal.otto.core.designsystem.components.ot.OtButton
import io.thernal.otto.core.designsystem.components.ot.OtEmphasis
import io.thernal.otto.core.designsystem.components.ot.otTopRule
import io.thernal.otto.core.designsystem.foundation.ot.OtSpace
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import org.jetbrains.compose.resources.stringResource
import otto.features.sessions.impl.generated.resources.Res
import otto.features.sessions.impl.generated.resources.new_agent_message
import otto.features.sessions.impl.generated.resources.new_agent_start
import otto.features.sessions.impl.generated.resources.new_agent_starting

/** What the agent is to do; it grows with the words, and may stay empty. */
@Composable
internal fun NewAgentInput(
    draft: State<String>,
    onDraft: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = OtTheme.colors
    val shape = RoundedCornerShape(OtTheme.metrics.radiusLg)
    val style = OtTheme.type.read.copy(color = colors.content01)
    val interaction = remember { MutableInteractionSource() }
    val isFocused by interaction.collectIsFocusedAsState()
    BasicTextField(
        value = draft.value,
        onValueChange = onDraft,
        modifier = modifier.fillMaxWidth(),
        textStyle = style,
        cursorBrush = SolidColor(colors.content01),
        interactionSource = interaction,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        decorationBox = { field ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(color = colors.background03, shape = shape)
                    .border(
                        width = 1.dp,
                        color = if (isFocused) {
                            colors.overlay25
                        } else {
                            colors.border01
                        },
                        shape = shape,
                    )
                    .heightIn(min = InputLeast)
                    .padding(OtSpace.s16),
            ) {
                if (draft.value.isEmpty()) {
                    BasicText(
                        text = stringResource(Res.string.new_agent_message),
                        style = style.copy(color = colors.content05),
                    )
                }
                field()
            }
        },
    )
}

/** Starts the agent; the page's one loud button, always in reach under what scrolls. */
@Composable
internal fun NewAgentStart(
    state: State<NewAgentInputState>,
    onStart: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val input = state.value
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(OtTheme.colors.background01)
            .otTopRule(OtTheme.colors.border01)
            .padding(horizontal = OtSpace.s12, vertical = OtSpace.s8),
    ) {
        OtButton(
            label = stringResource(
                if (input.isStarting) {
                    Res.string.new_agent_starting
                } else {
                    Res.string.new_agent_start
                },
            ),
            onClick = onStart,
            modifier = Modifier.fillMaxWidth(),
            emphasis = OtEmphasis.Primary,
            enabled = input.canStart,
        )
    }
}

private val InputLeast = 136.dp

@DsPreview
@Composable
private fun Preview() {
    NewAgentStart(state = rememberUpdatedState(NewAgentInputState(canStart = true, isStarting = false)), onStart = {})
}
