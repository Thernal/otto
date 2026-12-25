package io.thernal.otto.features.sessions.impl.presentation.view.group.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.thernal.otto.core.designsystem.foundation.ot.OtSpace
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import org.jetbrains.compose.resources.stringResource
import otto.features.sessions.impl.generated.resources.Res
import otto.features.sessions.impl.generated.resources.group_notes_choose
import otto.features.sessions.impl.generated.resources.group_notes_reading

/** What a tap does while a line is to be chosen. */
@Composable
internal fun GroupNoteHint(
    isReading: Boolean,
    modifier: Modifier = Modifier,
) {
    BasicText(
        text = stringResource(
            if (isReading) {
                Res.string.group_notes_reading
            } else {
                Res.string.group_notes_choose
            },
        ),
        style = noteStyle().copy(color = OtTheme.colors.content03),
        modifier = modifier
            .fillMaxWidth()
            .background(OtTheme.colors.background02)
            .padding(horizontal = OtSpace.s16, vertical = OtSpace.s8),
    )
}

@DsPreview
@Composable
private fun Preview() {
    GroupNoteHint(isReading = false)
}
