package io.thernal.otto.desktop.desk

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/** The quiet sentence under a page's top bar. */
@Composable
internal fun DeskPageLede(
    text: AnnotatedString,
    modifier: Modifier = Modifier,
) {
    DsText(text = text, modifier = modifier, style = DsTheme.typography.body, color = DsTheme.colors.content02)
}
