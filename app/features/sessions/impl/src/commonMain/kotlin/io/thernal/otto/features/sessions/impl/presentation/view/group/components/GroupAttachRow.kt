package io.thernal.otto.features.sessions.impl.presentation.view.group.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import io.thernal.otto.core.designsystem.components.ot.OtAction
import io.thernal.otto.core.designsystem.components.ot.OtActionBar
import io.thernal.otto.core.designsystem.components.ot.OtEmphasis
import io.thernal.otto.core.designsystem.foundation.ot.OtSpace
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.features.sessions.impl.presentation.view.group.attach.contract.GroupAttachState
import org.jetbrains.compose.resources.stringResource
import otto.features.sessions.impl.generated.resources.Res
import otto.features.sessions.impl.generated.resources.chat_file_uploading
import otto.features.sessions.impl.generated.resources.chat_photo_detail
import otto.features.sessions.impl.generated.resources.group_attach_file
import otto.features.sessions.impl.generated.resources.group_attaching

/** What the attach key opens: a photo or a file, each the system's picker; one the platform lacks is left out. */
@Composable
internal fun GroupAttachRow(
    onPhoto: (() -> Unit)?,
    onFile: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val photo = stringResource(Res.string.chat_photo_detail)
    val file = stringResource(Res.string.group_attach_file)
    OtActionBar(
        actions = listOfNotNull(
            onPhoto?.let { pick -> OtAction(label = photo, emphasis = OtEmphasis.Secondary, onClick = pick) },
            onFile?.let { pick -> OtAction(label = file, emphasis = OtEmphasis.Secondary, onClick = pick) },
        ),
        modifier = modifier,
    )
}

/** A photo or a file on its way into the terminal: its name, and how much of a file is up. */
@Composable
internal fun GroupAttachLine(
    attach: GroupAttachState,
    modifier: Modifier = Modifier,
) {
    val name = attach.name ?: return
    BasicText(
        text = if (attach.percent == 0) {
            stringResource(Res.string.group_attaching, name)
        } else {
            stringResource(Res.string.chat_file_uploading, name, attach.percent)
        },
        modifier = modifier
            .fillMaxWidth()
            .background(OtTheme.colors.background01)
            .padding(horizontal = OtSpace.s16, vertical = OtSpace.s6),
        style = OtTheme.type.small.copy(color = OtTheme.colors.content04),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@DsPreview
@Composable
private fun Preview() {
    GroupAttachRow(onPhoto = {}, onFile = {})
}
