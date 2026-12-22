package io.thernal.otto.features.otto.impl.presentation.view.otto.components

import io.thernal.otto.features.otto.impl.presentation.view.otto.action.model.OttoActionItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.action.model.OttoActionOutcomeItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.action.model.OttoActionPhase
import io.thernal.otto.features.otto.impl.presentation.view.otto.action.model.OttoActionSheetItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.action.model.OttoActionTrustItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.action.preview.OttoActionSheetStatePreviewProvider
import otto.features.otto.impl.generated.resources.Res
import otto.features.otto.impl.generated.resources.otto_action_decline
import otto.features.otto.impl.generated.resources.otto_action_on_mac
import otto.features.otto.impl.generated.resources.otto_action_run_confirm
import otto.features.otto.impl.generated.resources.otto_action_signed_by
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewParameter
import io.thernal.otto.core.designsystem.components.button.DsButton
import io.thernal.otto.core.designsystem.components.button.DsButtonEmphasis
import io.thernal.otto.core.designsystem.components.button.emphasis.secondary
import io.thernal.otto.core.designsystem.components.markdown.DsMarkdown
import io.thernal.otto.core.designsystem.components.tag.DsTag
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import io.thernal.otto.core.designsystem.overlay.api.presentation.sheet.OverlayBottomSheet
import org.jetbrains.compose.resources.stringResource

/** The sheet shows while there is a [sheet] and the [card] it is about. */
@Immutable
internal data class OttoActionSheetState(
    val card: OttoActionItem?,
    val sheet: OttoActionSheetItem?,
)

@Immutable
internal data class OttoActionSheetCallbacks(
    val onClose: () -> Unit,
    val onInput: (OttoActionInputChange) -> Unit,
    val onRun: () -> Unit,
    val onDecline: () -> Unit,
    val onPairAgain: () -> Unit,
)

/**
 * Where an open card is run: what it is for, exactly what runs, the keys that signed it, the inputs it takes, then Run
 * — after the owner's check — or Decline, and what the Mac made of it. A card the phone cannot vouch for shows what it
 * is for and what runs, why it is not trusted, and only Decline — and Pair again, when that would trust it.
 */
@Composable
internal fun OttoActionSheet(
    state: State<OttoActionSheetState>,
    callbacks: OttoActionSheetCallbacks,
) {
    val card = state.value.card
    val sheet = state.value.sheet

    OverlayBottomSheet(
        isVisible = card != null && sheet != null,
        onDismissRequest = callbacks.onClose,
    ) {
        if (card != null && sheet != null) {
            Content(card = card, sheet = sheet, callbacks = callbacks)
        }
    }
}

@Composable
private fun Content(
    card: OttoActionItem,
    sheet: OttoActionSheetItem,
    callbacks: OttoActionSheetCallbacks,
) {
    val space = DsTheme.space

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = DsTheme.size.sheetMax)
            .navigationBarsPadding()
            .padding(vertical = space.space12),
        verticalArrangement = Arrangement.spacedBy(space.space12),
    ) {
        Details(
            card = card,
            sheet = sheet,
            callbacks = callbacks,
            modifier = Modifier
                .weight(weight = 1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = space.gutter),
        )
        // Pinned under what scrolls: the answer is never below a long script.
        if (card.phase == OttoActionPhase.Open) {
            val answersModifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = space.gutter)
            if (card.trust == OttoActionTrustItem.Verified) {
                Row(
                    modifier = answersModifier,
                    horizontalArrangement = Arrangement.spacedBy(space.space8),
                ) {
                    DsButton(
                        onClick = callbacks.onDecline,
                        modifier = Modifier.weight(1f),
                        emphasis = DsButtonEmphasis.secondary,
                        enabled = !sheet.isSending,
                    ) {
                        DsText(text = stringResource(Res.string.otto_action_decline))
                    }
                    DsButton(
                        onClick = callbacks.onRun,
                        modifier = Modifier.weight(1f),
                        enabled = sheet.invalid.isEmpty() && !sheet.isSending,
                    ) {
                        DsText(text = stringResource(Res.string.otto_action_run_confirm))
                    }
                }
            } else {
                OttoActionUnverifiedButtons(
                    trust = card.trust,
                    isSending = sheet.isSending,
                    onPairAgain = callbacks.onPairAgain,
                    onDecline = callbacks.onDecline,
                    modifier = answersModifier,
                )
            }
        }
    }
}

/** What the card is and what it runs, its inputs and how the last try went. */
@Composable
private fun Details(
    card: OttoActionItem,
    sheet: OttoActionSheetItem,
    callbacks: OttoActionSheetCallbacks,
    modifier: Modifier = Modifier,
) {
    val space = DsTheme.space
    val typography = DsTheme.typography

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(space.space12)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(space.space8),
        ) {
            DsText(
                text = card.title,
                modifier = Modifier.weight(1f),
                style = typography.title,
            )
            DsTag(text = card.statusLabel(), icon = card.statusIcon())
        }
        DsText(
            text = stringResource(Res.string.otto_action_on_mac, card.mac),
            style = typography.caption,
            color = DsTheme.colors.content03,
        )
        DsMarkdown(text = card.purpose, style = typography.body)
        OttoActionRunBlock(run = card.run)
        val isVerified = card.trust == OttoActionTrustItem.Verified
        OttoActionTrustLine(trust = card.trust, mac = card.mac)
        card.kid?.takeIf { isVerified }?.let { kid ->
            DsText(
                text = stringResource(Res.string.otto_action_signed_by, card.mac, kid),
                style = typography.caption,
                color = DsTheme.colors.content03,
            )
        }
        if (isVerified && card.phase == OttoActionPhase.Open) {
            OttoActionInputs(
                inputs = card.inputs,
                values = sheet.values,
                isEnabled = !sheet.isSending,
                onChange = callbacks.onInput,
            )
        }
        sheet.outcome?.let { outcome -> Outcome(outcome = outcome) }
    }
}

@Composable
private fun Outcome(outcome: OttoActionOutcomeItem) {
    val isTaken = outcome == OttoActionOutcomeItem.Taken

    DsText(
        text = outcome.label(),
        style = DsTheme.typography.label,
        color = if (isTaken) {
            DsTheme.colors.content01
        } else {
            DsTheme.colors.danger
        },
    )
}

@DsPreview
@Composable
private fun Preview(@PreviewParameter(OttoActionSheetStatePreviewProvider::class) state: OttoActionSheetState) {
    OttoActionSheet(
        state = rememberUpdatedState(state),
        callbacks = OttoActionSheetCallbacks(onClose = {}, onInput = {}, onRun = {}, onDecline = {}, onPairAgain = {}),
    )
}
