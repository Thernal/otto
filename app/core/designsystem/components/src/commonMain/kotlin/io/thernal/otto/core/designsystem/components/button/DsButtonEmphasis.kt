package io.thernal.otto.core.designsystem.components.button

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * How loud a button is, as Material's filled, tonal and text buttons: its container and content colours. [isFlat]
 * has no container (a text button). [isUnderlined] marks a label as a link.
 */
@Immutable
data class DsButtonEmphasis(
    val background: Color,
    val content: Color,
    val border: Color,
    val pressed: Color,
    val isFlat: Boolean,
    val isUnderlined: Boolean,
) {
    companion object
}
