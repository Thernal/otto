package io.thernal.otto.features.sessions.impl.presentation.view.closed

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import otto.features.sessions.impl.generated.resources.Res
import otto.features.sessions.impl.generated.resources.closed_read_only
import otto.features.sessions.impl.generated.resources.closed_reopen
import otto.features.sessions.impl.generated.resources.closed_when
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
import io.thernal.otto.core.designsystem.components.readonlyfoot.DsReadOnlyFoot
import io.thernal.otto.core.designsystem.components.state.DsAgentState
import io.thernal.otto.core.designsystem.components.state.DsState
import io.thernal.otto.core.designsystem.components.state.DsStateSaid
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import io.thernal.otto.features.sessions.impl.presentation.view.closed.components.ClosedChatThread
import io.thernal.otto.features.sessions.impl.presentation.view.closed.contract.ClosedChatCallbacks
import io.thernal.otto.features.sessions.impl.presentation.view.closed.contract.ClosedChatIntent
import io.thernal.otto.features.sessions.impl.presentation.view.closed.contract.ClosedChatState
import io.thernal.otto.features.sessions.impl.presentation.view.closed.model.ClosedChatHead
import org.jetbrains.compose.resources.stringResource

/** A closed chat: its result on top, its messages, and in the composer's place that it is read-only — and Reopen. */
@Composable
internal fun ClosedChatContent(
    state: State<ClosedChatState>,
    onIntent: (ClosedChatIntent) -> Unit,
    callbacks: ClosedChatCallbacks,
    modifier: Modifier = Modifier,
) {
    val head = state.value.head
    val space = DsTheme.space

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
                    DsText(
                        text = head.name,
                        style = DsTheme.typography.heading,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(space.space4),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        DsStateSaid(
                            state = DsAgentState.Closed,
                            word = stringResource(Res.string.closed_when, head.closed),
                            style = DsTheme.typography.caption,
                        )
                        val rest = listOfNotNull(head.model, head.repo)
                        if (rest.isNotEmpty()) {
                            DsText(
                                text = rest.joinToString(separator = " · ", prefix = "· "),
                                modifier = Modifier.weight(weight = 1f, fill = false),
                                style = DsTheme.typography.caption,
                                color = DsTheme.colors.content02,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
            ClosedChatThread(state = state, onIntent = onIntent, modifier = Modifier.weight(1f))
            DsReadOnlyFoot(
                text = stringResource(Res.string.closed_read_only),
                actionLabel = stringResource(Res.string.closed_reopen),
                onAction = callbacks.onReopen,
                modifier = Modifier.navigationBarsPadding(),
            )
        }
    }
}

@DsPreview
@Composable
private fun Preview() {
    ClosedChatContent(
        state = rememberUpdatedState(
            ClosedChatState(
                head = ClosedChatHead(
                    name = "Push routes",
                    state = DsState.Done,
                    closed = "Today 11:40",
                    model = "Sonnet",
                    repo = "Otto · mac",
                    result = "Every push carries a route.",
                    checked = "cargo test — 22 passed",
                    work = "feat/push-route · 52m",
                ),
                before = "8b21",
                isLoaded = true,
            ),
        ),
        onIntent = {},
        callbacks = ClosedChatCallbacks(onBack = {}, onReopen = {}),
    )
}
