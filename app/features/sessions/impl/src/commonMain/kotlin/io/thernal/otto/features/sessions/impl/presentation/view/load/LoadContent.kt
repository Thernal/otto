package io.thernal.otto.features.sessions.impl.presentation.view.load

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewParameter
import otto.features.sessions.impl.generated.resources.Res
import otto.features.sessions.impl.generated.resources.load_title
import otto.features.sessions.impl.generated.resources.sessions_back
import com.composables.icons.lucide.ArrowLeft
import com.composables.icons.lucide.Lucide
import io.thernal.otto.core.designsystem.components.appbar.DsAppBar
import io.thernal.otto.core.designsystem.components.button.DsButtonEmphasis
import io.thernal.otto.core.designsystem.components.button.DsButtonSize
import io.thernal.otto.core.designsystem.components.button.DsIconButton
import io.thernal.otto.core.designsystem.components.button.emphasis.quiet
import io.thernal.otto.core.designsystem.components.button.size.small
import io.thernal.otto.core.designsystem.components.page.DsPage
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import io.thernal.otto.features.sessions.impl.presentation.view.load.components.LoadBody
import io.thernal.otto.features.sessions.impl.presentation.view.load.components.LoadComputerChoice
import io.thernal.otto.features.sessions.impl.presentation.view.load.contract.LoadCallbacks
import io.thernal.otto.features.sessions.impl.presentation.view.load.contract.LoadState
import io.thernal.otto.features.sessions.impl.presentation.view.load.preview.LoadStatePreviewProvider
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun LoadContent(
    state: State<LoadState>,
    callbacks: LoadCallbacks,
    modifier: Modifier = Modifier,
) {
    val load = state.value

    DsPage(modifier = modifier) {
        Column(modifier = Modifier.fillMaxSize()) {
            DsAppBar(
                navigation = {
                    DsIconButton(
                        icon = Lucide.ArrowLeft,
                        contentDescription = stringResource(Res.string.sessions_back),
                        onClick = callbacks.onBack,
                        emphasis = DsButtonEmphasis.quiet,
                        size = DsButtonSize.small,
                    )
                },
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    DsText(text = stringResource(Res.string.load_title), style = DsTheme.typography.heading)
                    if (load.computers.isNotEmpty()) {
                        LoadComputerChoice(
                            name = load.computers,
                            chosen = load.chosen,
                            choices = load.choices,
                            onChoose = callbacks.onChoose,
                        )
                    }
                }
            }
            LoadBody(state = state, modifier = Modifier.weight(1f), onAgree = callbacks.onAgree)
        }
    }
}

@DsPreview
@Composable
private fun Preview(@PreviewParameter(LoadStatePreviewProvider::class) state: LoadState) {
    LoadContent(state = rememberUpdatedState(state), callbacks = LoadCallbacks(onBack = {}))
}
