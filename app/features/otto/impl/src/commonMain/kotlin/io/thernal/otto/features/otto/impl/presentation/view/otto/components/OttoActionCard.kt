package io.thernal.otto.features.otto.impl.presentation.view.otto.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewParameter
import otto.features.otto.impl.generated.resources.Res
import otto.features.otto.impl.generated.resources.otto_action_ios_note
import otto.features.otto.impl.generated.resources.otto_action_left
import otto.features.otto.impl.generated.resources.otto_action_no_lock_note
import otto.features.otto.impl.generated.resources.otto_action_not_matching
import otto.features.otto.impl.generated.resources.otto_action_on_mac
import otto.features.otto.impl.generated.resources.otto_action_review
import otto.features.otto.impl.generated.resources.otto_action_run
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.SquareTerminal
import io.thernal.otto.core.designsystem.components.button.DsButton
import io.thernal.otto.core.designsystem.components.button.DsButtonEmphasis
import io.thernal.otto.core.designsystem.components.button.DsButtonSize
import io.thernal.otto.core.designsystem.components.button.emphasis.primary
import io.thernal.otto.core.designsystem.components.button.emphasis.secondary
import io.thernal.otto.core.designsystem.components.button.size.small
import io.thernal.otto.core.designsystem.components.icon.DsIcon
import io.thernal.otto.core.designsystem.components.markdown.DsMarkdown
import io.thernal.otto.core.designsystem.components.say.DsSay
import io.thernal.otto.core.designsystem.components.say.DsSayCallbacks
import io.thernal.otto.core.designsystem.components.say.DsSayLanded
import io.thernal.otto.core.designsystem.components.state.DsState
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import io.thernal.otto.features.otto.impl.presentation.view.otto.action.model.OttoActionItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.action.model.OttoActionPhase
import io.thernal.otto.features.otto.impl.presentation.view.otto.action.model.OttoActionTrustItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.action.preview.OttoActionItemPreviewProvider
import org.jetbrains.compose.resources.stringResource

/**
 * A command Otto asks to run, drawn as Otto's word: its state's glyph and title, then — folded under it — on which
 * computer, where it stands, what it is for and what it printed. An open one waits on you, so its side is ruled amber,
 * and while it is fit to run its Run key opens the sheet where it is run or declined. One not verified as its
 * computer's says why and offers Review; one whose digest is not the phone's, or on a phone that cannot run commands,
 * says so and offers nothing.
 */
@Composable
internal fun OttoActionCard(
    card: OttoActionItem,
    onRun: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var isOpen by rememberSaveable(card.id) { mutableStateOf(card.phase.isShownOpen()) }
    val key = card.key()
    val status = card.statusSaid()

    DsSay(
        title = card.title,
        isOpen = isOpen,
        callbacks = DsSayCallbacks(onToggle = { isOpen = !isOpen }),
        modifier = modifier,
        state = card.phase.toDsState(),
        stateDescription = status,
        landed = when (card.phase) {
            OttoActionPhase.Open -> DsSayLanded.Attention
            OttoActionPhase.Failed -> DsSayLanded.Failed
            OttoActionPhase.Running, OttoActionPhase.Done, OttoActionPhase.Declined, OttoActionPhase.Expired -> null
        },
        keys = key?.let { shown ->
            {
                DsButton(
                    onClick = { onRun(card.id) },
                    emphasis = if (shown == ActionKey.Run) {
                        DsButtonEmphasis.primary
                    } else {
                        DsButtonEmphasis.secondary
                    },
                    size = DsButtonSize.small,
                ) {
                    DsText(
                        text = stringResource(
                            if (shown == ActionKey.Run) {
                                Res.string.otto_action_run
                            } else {
                                Res.string.otto_action_review
                            },
                        ),
                    )
                }
            }
        },
        description = { ActionDescription(card = card, status = status) },
    )
}

/** Under the title: the computer and where the command stands, what it is for, then what its phase has to say. */
@Composable
private fun ActionDescription(
    card: OttoActionItem,
    status: String,
) {
    val typography = DsTheme.typography
    val colors = DsTheme.colors

    Row(
        horizontalArrangement = Arrangement.spacedBy(DsTheme.space.space4),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DsIcon(
            icon = Lucide.SquareTerminal,
            contentDescription = null,
            size = DsTheme.size.iconSm,
            tint = colors.content02,
        )
        DsText(
            text = stringResource(Res.string.otto_action_on_mac, card.mac) + SEPARATOR + status,
            style = typography.caption,
            color = colors.content02,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
    DsMarkdown(text = card.purpose)
    when (card.phase) {
        OttoActionPhase.Open -> OpenNote(card = card)

        OttoActionPhase.Done, OttoActionPhase.Failed -> OttoActionOutput(output = card.output)

        OttoActionPhase.Declined, OttoActionPhase.Expired -> card.error?.let { error ->
            DsText(text = error, style = typography.caption, color = colors.content02)
        }

        OttoActionPhase.Running -> Unit
    }
}

/** Why an open command cannot be run from here, when it cannot. */
@Composable
private fun OpenNote(card: OttoActionItem) {
    val caption = DsTheme.typography.caption
    val colors = DsTheme.colors

    when {
        card.trust != OttoActionTrustItem.Verified -> OttoActionTrustLine(trust = card.trust, mac = card.mac)

        !card.isDigestMatching -> DsText(
            text = stringResource(Res.string.otto_action_not_matching),
            style = caption,
            color = colors.danger,
        )

        !card.isRunAvailable -> DsText(
            text = stringResource(Res.string.otto_action_ios_note),
            style = caption,
            color = colors.content02,
        )

        !card.isScreenLockSet -> DsText(
            text = stringResource(Res.string.otto_action_no_lock_note),
            style = caption,
            color = colors.attention,
        )
    }
}

/** Where the command stands, said whole: the time an open one has left, how a finished one ended. */
@Composable
private fun OttoActionItem.statusSaid(): String {
    val label = statusLabel()
    return if (phase == OttoActionPhase.Open) {
        stringResource(Res.string.otto_action_left, label)
    } else {
        label
    }
}

/** The one key an open command offers: Run once it is fit to run, Review when it is not verified as its computer's. */
private enum class ActionKey { Run, Review }

private fun OttoActionItem.key(): ActionKey? {
    return when {
        phase != OttoActionPhase.Open -> null
        trust != OttoActionTrustItem.Verified -> ActionKey.Review.takeIf { isRunAvailable }
        isDigestMatching && isRunAvailable && isScreenLockSet -> ActionKey.Run
        else -> null
    }
}

/** A command that waits, runs or failed shows what is under its title; a settled one folds. */
private fun OttoActionPhase.isShownOpen(): Boolean {
    return this == OttoActionPhase.Open || this == OttoActionPhase.Running || this == OttoActionPhase.Failed
}

private fun OttoActionPhase.toDsState(): DsState {
    return when (this) {
        OttoActionPhase.Open -> DsState.Needs
        OttoActionPhase.Running -> DsState.Working
        OttoActionPhase.Done -> DsState.Done
        OttoActionPhase.Failed -> DsState.Failed
        OttoActionPhase.Declined -> DsState.Stopped
        OttoActionPhase.Expired -> DsState.Idle
    }
}

private const val SEPARATOR = " · "

@DsPreview
@Composable
private fun Preview(@PreviewParameter(OttoActionItemPreviewProvider::class) card: OttoActionItem) {
    OttoActionCard(card = card, onRun = {})
}
