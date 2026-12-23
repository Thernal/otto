package io.thernal.otto.features.home.impl.presentation.view.waiting.components

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import otto.features.home.impl.generated.resources.Res
import otto.features.home.impl.generated.resources.waiting_allow
import otto.features.home.impl.generated.resources.waiting_deny
import otto.features.home.impl.generated.resources.waiting_open
import io.thernal.otto.core.designsystem.components.ot.OtAction
import io.thernal.otto.core.designsystem.components.ot.OtAskCard
import io.thernal.otto.core.designsystem.foundation.ot.OtSpace
import io.thernal.otto.features.home.impl.presentation.view.waiting.model.WaitingAsk
import io.thernal.otto.features.home.impl.presentation.view.waiting.model.WaitingReply
import org.jetbrains.compose.resources.stringResource

/** An ask's card: its answers send at once; while one is on its way, the keys rest. */
@Composable
internal fun WaitingAskCard(
    ask: WaitingAsk,
    isSending: Boolean,
    onAnswer: (WaitingReply) -> Unit,
    onOpen: () -> Unit,
    onMenu: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val allow = stringResource(Res.string.waiting_allow)
    val deny = stringResource(Res.string.waiting_deny)
    val open = stringResource(Res.string.waiting_open)
    OtAskCard(
        state = ask.kind,
        title = ask.title,
        where = ask.where,
        ask = ask.ask,
        code = ask.code,
        answers = ask.answers.map { answer ->
            val reply = answer.reply
            OtAction(
                label = when (reply) {
                    is WaitingReply.Permit -> if (reply.isAllowed) {
                        allow
                    } else {
                        deny
                    }

                    is WaitingReply.Choose -> reply.label

                    WaitingReply.Open -> open
                },
                emphasis = answer.emphasis,
                onClick = {
                    when {
                        reply == WaitingReply.Open -> onOpen()
                        !isSending -> onAnswer(reply)
                    }
                },
            )
        },
        onOpen = onOpen,
        onMenu = onMenu,
        modifier = modifier.padding(horizontal = OtSpace.s12),
    )
}
