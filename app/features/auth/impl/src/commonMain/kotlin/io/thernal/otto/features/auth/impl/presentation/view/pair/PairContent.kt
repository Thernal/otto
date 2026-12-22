package io.thernal.otto.features.auth.impl.presentation.view.pair

import io.thernal.otto.features.auth.impl.presentation.components.AuthSteps
import io.thernal.otto.features.auth.impl.presentation.view.pair.components.PairButton
import io.thernal.otto.features.auth.impl.presentation.view.pair.components.PairCodeField
import io.thernal.otto.features.auth.impl.presentation.view.pair.components.PairLede
import io.thernal.otto.features.auth.impl.presentation.view.pair.components.PairScanner
import io.thernal.otto.features.auth.impl.presentation.view.pair.contract.PairIntent
import io.thernal.otto.features.auth.impl.presentation.view.pair.contract.PairState
import io.thernal.otto.features.auth.impl.presentation.view.pair.mapper.toPairButtonState
import io.thernal.otto.features.auth.impl.presentation.view.pair.components.PairNameField
import io.thernal.otto.features.auth.impl.presentation.view.pair.mapper.toPairCodeFieldCallbacks
import io.thernal.otto.features.auth.impl.presentation.view.pair.mapper.toPairNameFieldCallbacks
import io.thernal.otto.features.auth.impl.presentation.view.pair.mapper.toPairNameFieldState
import io.thernal.otto.features.auth.impl.presentation.view.pair.mapper.toPairCodeFieldState
import io.thernal.otto.features.auth.impl.presentation.view.pair.preview.PairStatePreviewProvider
import otto.features.auth.impl.generated.resources.Res
import otto.features.auth.impl.generated.resources.auth_pair_again_back
import otto.features.auth.impl.generated.resources.auth_pair_again_title
import otto.features.auth.impl.generated.resources.auth_pair_back
import otto.features.auth.impl.generated.resources.auth_pair_divider
import otto.features.auth.impl.generated.resources.auth_pair_title
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewParameter
import com.composables.icons.lucide.ArrowLeft
import com.composables.icons.lucide.Lucide
import io.thernal.otto.core.designsystem.components.appbar.DsAppBar
import io.thernal.otto.core.designsystem.components.button.DsButtonEmphasis
import io.thernal.otto.core.designsystem.components.button.DsButtonSize
import io.thernal.otto.core.designsystem.components.button.DsIconButton
import io.thernal.otto.core.designsystem.components.button.emphasis.quiet
import io.thernal.otto.core.designsystem.components.button.size.small
import io.thernal.otto.core.designsystem.components.divider.DsDivider
import io.thernal.otto.core.designsystem.components.page.DsPage
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import org.jetbrains.compose.resources.stringResource

/** [isAgain]: pairing again while paired — no first-run steps, and Back goes back rather than signing out. */
@Composable
internal fun PairContent(
    state: State<PairState>,
    onIntent: (PairIntent) -> Unit,
    isAgain: Boolean,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val space = DsTheme.space

    DsPage(modifier = modifier) {
        Column(modifier = Modifier.fillMaxSize()) {
            DsAppBar(
                navigation = {
                    DsIconButton(
                        icon = Lucide.ArrowLeft,
                        contentDescription = if (isAgain) {
                            stringResource(Res.string.auth_pair_again_back)
                        } else {
                            stringResource(Res.string.auth_pair_back)
                        },
                        onClick = onBack,
                        emphasis = DsButtonEmphasis.quiet,
                        size = DsButtonSize.small,
                    )
                },
            ) {
                if (!isAgain) {
                    AuthSteps(current = PAIR_STEP, modifier = Modifier.weight(1f))
                }
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(start = space.gutter, end = space.gutter, bottom = space.space20),
                verticalArrangement = Arrangement.spacedBy(space.space20),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(space.space8)) {
                    DsText(
                        text = if (isAgain) {
                            stringResource(Res.string.auth_pair_again_title)
                        } else {
                            stringResource(Res.string.auth_pair_title)
                        },
                        style = DsTheme.typography.headline,
                    )
                    PairLede()
                }
                PairNameField(
                    state = state.toPairNameFieldState(),
                    callbacks = onIntent.toPairNameFieldCallbacks(),
                )
                PairScanner(onScan = { text -> onIntent(PairIntent.Scan(text)) })
                DsDivider(label = stringResource(Res.string.auth_pair_divider))
                PairCodeField(
                    state = state.toPairCodeFieldState(),
                    callbacks = onIntent.toPairCodeFieldCallbacks(),
                )
                PairButton(
                    state = state.toPairButtonState(),
                    onClick = { onIntent(PairIntent.Submit) },
                )
            }
        }
    }
}

private const val PAIR_STEP = 2

@DsPreview
@Composable
private fun Preview(@PreviewParameter(PairStatePreviewProvider::class) state: PairState) {
    PairContent(state = rememberUpdatedState(state), onIntent = {}, isAgain = false, onBack = {})
}
