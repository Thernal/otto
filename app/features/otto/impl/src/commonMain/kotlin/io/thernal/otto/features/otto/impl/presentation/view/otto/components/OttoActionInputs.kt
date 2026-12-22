package io.thernal.otto.features.otto.impl.presentation.view.otto.components

import io.thernal.otto.features.otto.impl.presentation.view.otto.action.model.OttoActionInputItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.action.preview.OttoActionSheetStatePreviewProvider
import otto.features.otto.impl.generated.resources.Res
import otto.features.otto.impl.generated.resources.otto_action_too_long
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewParameter
import io.thernal.otto.core.designsystem.components.chip.DsChip
import io.thernal.otto.core.designsystem.components.field.DsTextField
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableMap
import org.jetbrains.compose.resources.stringResource

/** The owner's answer [value] to the input [inputId]. */
internal data class OttoActionInputChange(
    val inputId: String,
    val value: String,
)

/** A text field for each text input and a single-select of options for each choice; [values] by input id. */
@Composable
internal fun OttoActionInputs(
    inputs: ImmutableList<OttoActionInputItem>,
    values: ImmutableMap<String, String>,
    isEnabled: Boolean,
    onChange: (OttoActionInputChange) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(DsTheme.space.space12)) {
        inputs.forEach { input ->
            key(input.id) {
                val value = values[input.id].orEmpty()
                if (input.isChoice) {
                    Choice(input = input, value = value, isEnabled = isEnabled, onChange = onChange)
                } else {
                    TextInput(input = input, value = value, isEnabled = isEnabled, onChange = onChange)
                }
            }
        }
    }
}

@Composable
private fun TextInput(
    input: OttoActionInputItem,
    value: String,
    isEnabled: Boolean,
    onChange: (OttoActionInputChange) -> Unit,
) {
    DsTextField(
        text = rememberUpdatedState(value),
        onChange = { text -> onChange(OttoActionInputChange(inputId = input.id, value = text)) },
        label = input.label,
        placeholder = input.placeholder,
        error = if (value.length > input.limit) {
            stringResource(Res.string.otto_action_too_long, input.limit)
        } else {
            null
        },
        enabled = isEnabled,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Choice(
    input: OttoActionInputItem,
    value: String,
    isEnabled: Boolean,
    onChange: (OttoActionInputChange) -> Unit,
) {
    val space = DsTheme.space

    Column(verticalArrangement = Arrangement.spacedBy(space.space4)) {
        DsText(text = input.label, style = DsTheme.typography.caption, color = DsTheme.colors.content02)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(space.space8),
            verticalArrangement = Arrangement.spacedBy(space.space8),
        ) {
            input.options.forEach { option ->
                DsChip(
                    isSelected = option == value,
                    onClick = {
                        if (isEnabled) {
                            onChange(OttoActionInputChange(inputId = input.id, value = option))
                        }
                    },
                ) {
                    DsText(text = option)
                }
            }
        }
    }
}

@DsPreview
@Composable
private fun Preview(@PreviewParameter(OttoActionSheetStatePreviewProvider::class) state: OttoActionSheetState) {
    val card = state.card ?: return
    val sheet = state.sheet ?: return
    OttoActionInputs(inputs = card.inputs, values = sheet.values, isEnabled = true, onChange = {})
}
