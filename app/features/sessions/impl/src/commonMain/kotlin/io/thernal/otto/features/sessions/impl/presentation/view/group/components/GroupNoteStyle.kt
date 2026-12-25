package io.thernal.otto.features.sessions.impl.presentation.view.group.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextStyle
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme

/** The terminal's face, as large as what is read and written on a phone. */
@Composable
internal fun noteStyle(): TextStyle {
    return OtTheme.type.code.copy(fontSize = OtTheme.type.small.fontSize, color = OtTheme.colors.content01)
}
