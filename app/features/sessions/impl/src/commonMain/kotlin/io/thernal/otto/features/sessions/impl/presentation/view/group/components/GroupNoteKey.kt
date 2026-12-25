package io.thernal.otto.features.sessions.impl.presentation.view.group.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import io.thernal.otto.core.designsystem.foundation.ot.OtSpace
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview

/** A word that is pressed, as the terminal's own; [isStrong]: the one that is pressed the most. */
@Composable
internal fun GroupNoteKey(
    word: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isStrong: Boolean = false,
) {
    val metrics = OtTheme.metrics
    Box(
        modifier = modifier
            .defaultMinSize(minWidth = metrics.targetMin, minHeight = metrics.targetMin)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = OtSpace.s8),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = word,
            style = noteStyle().copy(
                color = if (isStrong) {
                    OtTheme.colors.content01
                } else {
                    OtTheme.colors.content04
                },
            ),
            maxLines = 1,
        )
    }
}

@DsPreview
@Composable
private fun Preview() {
    GroupNoteKey(word = "send now", onClick = {})
}
