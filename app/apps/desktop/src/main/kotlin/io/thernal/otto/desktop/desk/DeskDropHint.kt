package io.thernal.otto.desktop.desk

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/** Over the chat while files are dragged over it: where to let go. */
@Composable
internal fun DeskDropHint(modifier: Modifier = Modifier) {
    val colors = DsTheme.colors
    Box(
        modifier = modifier
            .padding(DsTheme.space.space12)
            .background(colors.background01.copy(alpha = VEIL), DsTheme.rounding.radiusLg)
            .border(width = EDGE, color = colors.interactive02, shape = DsTheme.rounding.radiusLg),
        contentAlignment = Alignment.Center,
    ) {
        DsText(text = "Drop to attach — Otto gets the file's path", style = DsTheme.typography.heading, color = colors.content01)
    }
}

private const val VEIL = 0.92f
private val EDGE = 2.dp
