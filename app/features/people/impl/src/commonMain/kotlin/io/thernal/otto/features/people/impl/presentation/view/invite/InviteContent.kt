package io.thernal.otto.features.people.impl.presentation.view.invite

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import io.thernal.otto.core.designsystem.components.ot.OtAction
import io.thernal.otto.core.designsystem.components.ot.OtActionBar
import io.thernal.otto.core.designsystem.components.ot.OtAppBar
import io.thernal.otto.core.designsystem.components.ot.OtEmphasis
import io.thernal.otto.core.designsystem.components.page.DsPage
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.features.people.impl.presentation.components.CentredPage
import io.thernal.otto.features.people.impl.presentation.components.CentredText
import io.thernal.otto.features.people.impl.presentation.components.ComputerChoice
import io.thernal.otto.features.people.impl.presentation.view.invite.components.InviteQr
import io.thernal.otto.features.people.impl.presentation.view.invite.contract.InviteIntent
import io.thernal.otto.features.people.impl.presentation.view.invite.contract.InviteState
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.first
import org.jetbrains.compose.resources.stringResource
import otto.features.people.impl.generated.resources.Res
import otto.features.people.impl.generated.resources.people_add
import otto.features.people.impl.generated.resources.people_invite_failed
import otto.features.people.impl.generated.resources.people_invite_opening
import otto.features.people.impl.generated.resources.people_invite_share
import otto.features.people.impl.generated.resources.people_invite_text
import otto.features.people.impl.generated.resources.people_invite_title
import otto.features.people.impl.generated.resources.people_retry

@Composable
internal fun InviteContent(
    state: State<InviteState>,
    onIntent: (InviteIntent) -> Unit,
    onShare: (url: String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val screen = state.value
    val invite = screen.invite
    DsPage(modifier = modifier) {
        Column(modifier = Modifier.fillMaxSize()) {
            OtAppBar(title = stringResource(Res.string.people_add), onBack = onBack)
            CentredPage {
                when {
                    invite != null -> {
                        InviteQr(rows = invite.qr.toImmutableList())
                        CentredText(text = stringResource(Res.string.people_invite_title))
                        CentredText(text = stringResource(Res.string.people_invite_text), isQuiet = true)
                    }

                    screen.hasFailed -> CentredText(text = stringResource(Res.string.people_invite_failed))

                    screen.isInviting || !screen.isLoaded -> CentredText(
                        text = stringResource(Res.string.people_invite_opening),
                        isQuiet = true,
                    )

                    else -> ComputerChoice(
                        computers = screen.computers,
                        onChoose = { macId -> onIntent(InviteIntent.Choose(macId = macId)) },
                    )
                }
            }
            val key = when {
                invite != null -> stringResource(Res.string.people_invite_share) to { onShare(invite.url) }
                screen.hasFailed -> stringResource(Res.string.people_retry) to { onIntent(InviteIntent.Retry) }
                else -> null
            }
            if (key != null) {
                OtActionBar(
                    actions = listOf(
                        OtAction(label = key.first, emphasis = OtEmphasis.Secondary, onClick = key.second),
                    ),
                    modifier = Modifier.background(OtTheme.colors.background01).navigationBarsPadding(),
                )
            }
        }
    }
}

@DsPreview
@Composable
private fun Preview() {
    InviteContent(
        state = rememberUpdatedState(InviteState(isLoaded = true, hasFailed = true)),
        onIntent = {},
        onShare = {},
        onBack = {},
    )
}
