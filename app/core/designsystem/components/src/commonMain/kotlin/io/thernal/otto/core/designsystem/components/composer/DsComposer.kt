package io.thernal.otto.core.designsystem.components.composer

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewParameter
import com.composables.icons.lucide.ArrowUp
import com.composables.icons.lucide.Lucide
import io.thernal.otto.core.designsystem.components.button.DsButtonSize
import io.thernal.otto.core.designsystem.components.button.DsIconButton
import io.thernal.otto.core.designsystem.components.button.size.small
import io.thernal.otto.core.designsystem.components.composer.preview.DsComposerPreview
import io.thernal.otto.core.designsystem.components.composer.preview.DsComposerPreviewProvider
import io.thernal.otto.core.designsystem.components.density.DsDensity
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.dimension.withFontScale
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/**
 * The message entry: a raised field 48 dp high (40 at [DsDensity.Desk]), outlined, with the [placeholder] while it is
 * empty, and one round key — inside its end on a touch screen, beside it at the desk: send, filled, disabled while the
 * draft is blank. The field grows with the draft a line at a time up to [maxLines], then scrolls inside, never
 * sideways; its corners stay, a pill while it holds one line, the keys staying at its foot. On a touch screen the keyboard's return is a
 * new line and the key sends; at the desk Enter sends and Shift+Enter is a new line. [description] is what a screen
 * reader says for the field ("Message Otto"); [sendDescription], which the key's tooltip shows too, names the key.
 * The field grows with the font size too. [maxLines] 1 makes it one line that sends on the keyboard's action. While
 * [isSending] the key turns a spinner; a send pressed meanwhile still reaches [onSend], which decides what to do.
 * A [focusRequester] lets the caller put the cursor in the field. [hasAttachments] — files put on the message — lets
 * it send with a blank draft. [attach], when given, is a key inside the field's end — the clip that opens the attach
 * menu ([DsComposerAttach]). [idle], when given, takes the send key's place while there is nothing to send — the
 * voice key: one round key, voice and then send, never both beside the field. With [enabled] off nothing is typed or
 * sent.
 */
@Composable
fun DsComposer(
    text: State<String>,
    onChange: (String) -> Unit,
    onSend: () -> Unit,
    placeholder: String,
    description: String,
    sendIcon: ImageVector,
    sendDescription: String,
    modifier: Modifier = Modifier,
    density: DsDensity = DsDensity.Touch,
    maxLines: Int = DRAFT_LINES,
    isSending: Boolean = false,
    focusRequester: FocusRequester? = null,
    hasAttachments: Boolean = false,
    attach: (@Composable () -> Unit)? = null,
    idle: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
) {
    val colors = DsTheme.colors
    val typography = DsTheme.typography
    val isTouch = density == DsDensity.Touch
    val height = if (isTouch) {
        DsTheme.frame.key
    } else {
        DsTheme.size.chip
    }
    val style = if (isTouch) {
        typography.body
    } else {
        typography.label
    }
    val canSend = enabled && (text.value.isNotBlank() || hasAttachments)
    // A phone's field holds its keys, as the design draws it; at the desk the key stands beside it.
    val key = @Composable {
        when {
            !canSend && !isSending && idle != null -> idle()

            isTouch -> DsComposerKey(
                icon = sendIcon,
                label = sendDescription,
                onClick = onSend,
                isFilled = canSend || isSending,
                isEnabled = canSend,
                isBusy = isSending,
            )

            else -> DsIconButton(
                icon = sendIcon,
                contentDescription = sendDescription,
                onClick = onSend,
                size = DsButtonSize.small,
                enabled = canSend,
                density = density,
                isBusy = isSending,
            )
        }
    }
    val isSingleLine = maxLines == 1
    val doesEnterSend = !isTouch && !isSingleLine
    // The field keeps its text and the caller mirrors it: the caller's text, a frame late, must not undo typing.
    var kept by remember { mutableStateOf(DsComposerText.of(text = text.value)) }
    val shown = kept.caller(text = text.value)
    SideEffect { kept = shown }
    val value = shown.field
    val shape = if (isTouch) {
        RoundedCornerShape(OtTheme.metrics.bar / 2)
    } else {
        DsTheme.rounding.radiusLg
    }
    val change = { next: TextFieldValue ->
        val before = kept.caller(text = text.value)
        kept = before.edited(next = next)
        if (next.text != before.field.text) {
            onChange(next.text)
        }
    }

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(DsTheme.space.space8),
        verticalAlignment = Alignment.Bottom,
    ) {
        BasicTextField(
            value = value,
            onValueChange = change,
            enabled = enabled,
            modifier = Modifier
                .weight(1f)
                .then(focusRequester?.let { Modifier.focusRequester(it) } ?: Modifier)
                .onPreviewKeyEvent { event ->
                    val isEnter = event.key == Key.Enter || event.key == Key.NumPadEnter
                    when {
                        !doesEnterSend || !isEnter || event.type != KeyEventType.KeyDown -> false

                        event.isShiftPressed -> {
                            change(value.withNewLine())
                            true
                        }

                        else -> {
                            if (canSend) {
                                onSend()
                            }
                            true
                        }
                    }
                }
                .defaultMinSize(minHeight = height.withFontScale())
                .background(color = OtTheme.colors.background03, shape = shape)
                .border(
                    width = DsTheme.borderWidth.outline,
                    color = OtTheme.colors.border02,
                    shape = shape,
                )
                .semantics { contentDescription = description },
            textStyle = style.copy(color = colors.content01),
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = if (isSingleLine) {
                    ImeAction.Send
                } else {
                    ImeAction.Default
                },
            ),
            keyboardActions = KeyboardActions(onSend = {
                if (canSend) {
                    onSend()
                }
            }),
            singleLine = isSingleLine,
            maxLines = maxLines,
            cursorBrush = SolidColor(colors.content01),
            decorationBox = { field ->
                Row(
                    modifier = Modifier.padding(
                        start = DsTheme.space.space16,
                        end = if (attach != null || isTouch) {
                            DsTheme.space.space4
                        } else {
                            DsTheme.space.space16
                        },
                    ),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Box(
                        contentAlignment = Alignment.CenterStart,
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = height.withFontScale())
                            .padding(vertical = DsTheme.space.space8),
                    ) {
                        if (value.text.isEmpty()) {
                            DsText(
                                text = placeholder,
                                style = style,
                                color = OtTheme.colors.content05,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        field()
                    }
                    if (attach != null) {
                        Box(
                            modifier = Modifier
                                .defaultMinSize(minHeight = height.withFontScale())
                                .padding(start = DsTheme.space.space4),
                            contentAlignment = Alignment.Center,
                        ) {
                            attach()
                        }
                    }
                    if (isTouch) {
                        key()
                    }
                }
            },
        )
        if (!isTouch) {
            key()
        }
    }
}

/** The selection replaced by a new line, the cursor after it. */
private fun TextFieldValue.withNewLine(): TextFieldValue {
    return TextFieldValue(
        text = text.replaceRange(startIndex = selection.min, endIndex = selection.max, replacement = "\n"),
        selection = TextRange(index = selection.min + 1),
    )
}

/** How many lines the draft grows to before it scrolls inside the field. */
private const val DRAFT_LINES = 6

@DsPreview
@Composable
private fun Preview(@PreviewParameter(DsComposerPreviewProvider::class) sample: DsComposerPreview) {
    DsComposer(
        text = rememberUpdatedState(sample.text),
        onChange = {},
        onSend = {},
        placeholder = "Message Otto",
        description = "Message Otto",
        sendIcon = Lucide.ArrowUp,
        sendDescription = "Send",
        density = sample.density,
    )
}
