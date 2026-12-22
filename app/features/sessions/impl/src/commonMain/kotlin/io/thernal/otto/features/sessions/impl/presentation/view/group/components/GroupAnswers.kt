package io.thernal.otto.features.sessions.impl.presentation.view.group.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import otto.features.sessions.impl.generated.resources.Res
import otto.features.sessions.impl.generated.resources.group_allow
import otto.features.sessions.impl.generated.resources.group_deny
import io.thernal.otto.core.designsystem.components.ot.OtAction
import io.thernal.otto.core.designsystem.components.ot.OtActionBar
import io.thernal.otto.core.designsystem.components.ot.OtEmphasis
import io.thernal.otto.features.sessions.impl.presentation.view.group.model.GroupReply
import kotlinx.collections.immutable.ImmutableList
import org.jetbrains.compose.resources.stringResource

/** The answers to what the shown agent asks; the last one the strongest. */
@Composable
internal fun GroupAnswers(
    answers: ImmutableList<GroupReply>,
    onAnswer: (GroupReply) -> Unit,
    modifier: Modifier = Modifier,
) {
    val allow = stringResource(Res.string.group_allow)
    val deny = stringResource(Res.string.group_deny)
    OtActionBar(
        actions = answers.mapIndexed { index, reply ->
            OtAction(
                label = when (reply) {
                    is GroupReply.Permit -> if (reply.isAllowed) {
                        allow
                    } else {
                        deny
                    }

                    is GroupReply.Choose -> reply.label
                },
                emphasis = if (index == answers.lastIndex) {
                    OtEmphasis.Primary
                } else {
                    OtEmphasis.Secondary
                },
                onClick = { onAnswer(reply) },
            )
        },
        modifier = modifier,
    )
}
