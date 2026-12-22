package io.thernal.otto.core.designsystem.components.field

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import io.thernal.otto.core.designsystem.components.button.DsButton
import io.thernal.otto.core.designsystem.components.button.DsButtonSize
import io.thernal.otto.core.designsystem.components.button.size.small
import io.thernal.otto.core.designsystem.components.composer.DsComposerText
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/**
 * Material's outlined text field: the [label] floats in the outline, [placeholder] shows while it is empty, and
 * the [hint] or [error] is the supporting text under it. [action], a small button, sits beside the outline, centred
 * on it at every text size, with the supporting text under both. [trailing], a quiet key inside the outline's end
 * (clearing a search). It holds one line, or grows to [maxLines] as the text wraps — a composer's message.
 */
@Composable
fun DsTextField(
    text: State<String>,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String? = null,
    hint: String? = null,
    error: String? = null,
    kind: DsTextFieldKind = DsTextFieldKind.Text,
    enabled: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    action: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    maxLines: Int = 1,
) {
    val typography = DsTheme.typography
    val inputStyle = when (kind) {
        DsTextFieldKind.Text -> typography.bodyLg
        DsTextFieldKind.Path -> typography.code
    }
    val note = error ?: hint
    // Material lifts the outline by half the floating label's line height; the outline's middle is below the field's.
    val density = LocalDensity.current
    val labelLift = if (label == null) {
        0
    } else {
        with(density) { MaterialTheme.typography.bodySmall.lineHeight.roundToPx() / 2 }
    }
    // The field keeps its text and the caller mirrors it: the caller's text, a frame late, must not undo typing.
    var kept by remember { mutableStateOf(DsComposerText.of(text = text.value)) }
    val shown = kept.caller(text = text.value)
    SideEffect { kept = shown }
    val change = { next: TextFieldValue ->
        val before = kept.caller(text = text.value)
        kept = before.edited(next = next)
        if (next.text != before.field.text) {
            onChange(next.text)
        }
    }
    val field: @Composable (Modifier) -> Unit = { fieldModifier ->
        OutlinedTextField(
            value = shown.field,
            onValueChange = change,
            modifier = fieldModifier,
            enabled = enabled,
            textStyle = inputStyle,
            label = label?.let { { Text(text = it) } },
            placeholder = placeholder?.let {
                { Text(text = it, style = inputStyle, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            },
            supportingText = note?.takeIf { action == null }?.let { { Text(text = it) } },
            isError = error != null,
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            trailingIcon = trailing,
            singleLine = maxLines == 1,
            maxLines = maxLines,
            shape = DsTheme.rounding.radiusXs,
        )
    }

    if (action == null) {
        field(modifier.fillMaxWidth())
        return
    }
    Column(modifier = modifier.fillMaxWidth()) {
        Row(horizontalArrangement = Arrangement.spacedBy(DsTheme.space.space8)) {
            field(
                Modifier
                    .weight(1f)
                    .alignBy { measured -> (measured.measuredHeight + labelLift) / 2 },
            )
            Box(modifier = Modifier.alignBy { measured -> measured.measuredHeight / 2 }) {
                action()
            }
        }
        if (note != null) {
            Text(
                text = note,
                // Material's own supporting text inset, as the field draws it without an action.
                modifier = Modifier.padding(
                    start = DsTheme.space.space16,
                    top = DsTheme.space.space4,
                    end = DsTheme.space.space16,
                ),
                color = if (error != null) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@DsPreview
@Composable
private fun Preview() {
    Column(verticalArrangement = Arrangement.spacedBy(DsTheme.space.space16)) {
        DsTextField(
            text = rememberUpdatedState(""),
            onChange = {},
            label = "Pairing code",
            placeholder = "otto://pair?code=…",
            hint = "Printed under the QR. It works for 5 minutes.",
            kind = DsTextFieldKind.Path,
        )
        DsTextField(
            text = rememberUpdatedState("K7Q4XP"),
            onChange = {},
            label = "Pairing code",
            error = "This code is not open any more.",
            kind = DsTextFieldKind.Path,
        )
        DsTextField(
            text = rememberUpdatedState("~/Desktop/Projects/Otto/app"),
            onChange = {},
            label = "Folder",
            hint = "On the Mac: ~ is its home.",
            kind = DsTextFieldKind.Path,
            action = {
                DsButton(onClick = {}, size = DsButtonSize.small) {
                    DsText(text = "Start")
                }
            },
        )
    }
}
