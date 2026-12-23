package io.thernal.otto.features.sessions.impl.presentation.view.group.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import io.thernal.otto.core.designsystem.components.ot.OtButton
import io.thernal.otto.core.designsystem.foundation.ot.OtSpace
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import org.jetbrains.compose.resources.stringResource
import otto.features.sessions.impl.generated.resources.Res
import otto.features.sessions.impl.generated.resources.group_elsewhere
import otto.features.sessions.impl.generated.resources.group_open_chat

/** What stands for the terminal of an agent that was opened outside Otto: the phone has only what it wrote. */
@Composable
internal fun GroupElsewhere(
    onChat: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(OtSpace.s24),
        verticalArrangement = Arrangement.spacedBy(space = OtSpace.s16, alignment = Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BasicText(
            text = stringResource(Res.string.group_elsewhere),
            style = OtTheme.type.small.copy(color = OtTheme.colors.content04, textAlign = TextAlign.Center),
        )
        OtButton(label = stringResource(Res.string.group_open_chat), onClick = onChat)
    }
}

@DsPreview
@Composable
private fun Preview() {
    GroupElsewhere(onChat = {})
}
