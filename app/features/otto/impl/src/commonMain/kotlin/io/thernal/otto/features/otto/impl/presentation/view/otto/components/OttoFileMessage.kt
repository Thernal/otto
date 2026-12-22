package io.thernal.otto.features.otto.impl.presentation.view.otto.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import io.thernal.otto.features.otto.impl.presentation.view.otto.file.model.OttoFileItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.file.model.OttoFilePhase
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoMessageItem

/** Otto's message that hands the owner a file: the file's card, and the time under it. */
@Composable
internal fun OttoFileMessage(
    message: OttoMessageItem,
    file: OttoFileItem,
    phase: State<OttoFilePhase>,
    onOpen: (OttoFileItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val card = remember(file) { derivedStateOf { OttoFileCardState(file = file, phase = phase.value) } }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(DsTheme.space.space4),
    ) {
        OttoFileCard(state = card, onOpen = onOpen)
        DsText(text = message.time, style = DsTheme.typography.caption, color = DsTheme.colors.content04)
    }
}
