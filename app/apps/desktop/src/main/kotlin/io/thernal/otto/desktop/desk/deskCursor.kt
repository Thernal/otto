package io.thernal.otto.desktop.desk

import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/** The ring around the row the column's cursor stands on. */
@Composable
internal fun Modifier.deskCursor(isCursor: Boolean): Modifier = if (isCursor) {
    border(DsTheme.borderWidth.focus, DsTheme.colors.interactive02, DsTheme.rounding.radiusXs)
} else {
    this
}
