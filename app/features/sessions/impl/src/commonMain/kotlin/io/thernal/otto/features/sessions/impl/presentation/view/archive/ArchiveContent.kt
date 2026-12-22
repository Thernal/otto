package io.thernal.otto.features.sessions.impl.presentation.view.archive

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewParameter
import otto.features.sessions.impl.generated.resources.Res
import otto.features.sessions.impl.generated.resources.archive_clear
import otto.features.sessions.impl.generated.resources.archive_search
import otto.features.sessions.impl.generated.resources.archive_title
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.X
import io.thernal.otto.core.designsystem.components.appbar.DsAppBar
import io.thernal.otto.core.designsystem.components.button.DsButtonEmphasis
import io.thernal.otto.core.designsystem.components.button.DsButtonSize
import io.thernal.otto.core.designsystem.components.button.DsIconButton
import io.thernal.otto.core.designsystem.components.button.emphasis.quiet
import io.thernal.otto.core.designsystem.components.button.size.small
import io.thernal.otto.core.designsystem.components.field.DsTextField
import io.thernal.otto.core.designsystem.components.page.DsPage
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import io.thernal.otto.features.sessions.impl.presentation.view.archive.components.ArchiveList
import io.thernal.otto.features.sessions.impl.presentation.view.archive.contract.ArchiveCallbacks
import io.thernal.otto.features.sessions.impl.presentation.view.archive.contract.ArchiveIntent
import io.thernal.otto.features.sessions.impl.presentation.view.archive.contract.ArchiveState
import io.thernal.otto.features.sessions.impl.presentation.view.archive.preview.ArchiveStatePreviewProvider
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun ArchiveContent(
    state: State<ArchiveState>,
    onIntent: (ArchiveIntent) -> Unit,
    callbacks: ArchiveCallbacks,
    modifier: Modifier = Modifier,
) {
    val query = remember(state) { derivedStateOf { state.value.query } }

    DsPage(modifier = modifier) {
        Column(modifier = Modifier.fillMaxSize()) {
            DsAppBar {
                Column(modifier = Modifier.weight(1f)) {
                    DsText(text = stringResource(Res.string.archive_title), style = DsTheme.typography.heading)
                    if (state.value.count > 0) {
                        DsText(
                            text = state.value.count.toString(),
                            style = DsTheme.typography.captionNum,
                            color = DsTheme.colors.content02,
                        )
                    }
                }
            }
            DsTextField(
                text = query,
                onChange = { text -> onIntent(ArchiveIntent.Query(text)) },
                modifier = Modifier.padding(horizontal = DsTheme.space.gutter),
                placeholder = stringResource(Res.string.archive_search),
                trailing = if (query.value.isEmpty()) {
                    null
                } else {
                    {
                        DsIconButton(
                            icon = Lucide.X,
                            contentDescription = stringResource(Res.string.archive_clear),
                            onClick = { onIntent(ArchiveIntent.Query("")) },
                            emphasis = DsButtonEmphasis.quiet,
                            size = DsButtonSize.small,
                        )
                    }
                },
            )
            ArchiveList(state = state, onIntent = onIntent, callbacks = callbacks, modifier = Modifier.weight(1f))
        }
    }
}

@DsPreview
@Composable
private fun Preview(@PreviewParameter(ArchiveStatePreviewProvider::class) state: ArchiveState) {
    ArchiveContent(
        state = rememberUpdatedState(state),
        onIntent = {},
        callbacks = ArchiveCallbacks(onOpen = {}),
    )
}
