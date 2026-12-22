package io.thernal.otto.features.otto.impl.presentation.view.otto.components

import io.thernal.otto.features.otto.impl.presentation.view.otto.action.model.OttoActionTrustItem
import otto.features.otto.impl.generated.resources.Res
import otto.features.otto.impl.generated.resources.otto_action_decline
import otto.features.otto.impl.generated.resources.otto_action_pair_again
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.thernal.otto.core.designsystem.components.button.DsButton
import io.thernal.otto.core.designsystem.components.button.DsButtonEmphasis
import io.thernal.otto.core.designsystem.components.button.emphasis.secondary
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import org.jetbrains.compose.resources.stringResource

/**
 * What the sheet of an open card the phone cannot vouch for offers: Decline, then Pair again when that would make its
 * cards trusted — no pin for the Mac, or a pin of other keys.
 */
@Composable
internal fun OttoActionUnverifiedButtons(
    trust: OttoActionTrustItem,
    isSending: Boolean,
    onPairAgain: () -> Unit,
    onDecline: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isPairingAgain = trust == OttoActionTrustItem.NoPin || trust == OttoActionTrustItem.OtherKey

    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(DsTheme.space.space8)) {
        DsButton(
            onClick = onDecline,
            modifier = Modifier.weight(1f),
            emphasis = DsButtonEmphasis.secondary,
            enabled = !isSending,
        ) {
            DsText(text = stringResource(Res.string.otto_action_decline))
        }
        if (isPairingAgain) {
            DsButton(onClick = onPairAgain, modifier = Modifier.weight(1f), enabled = !isSending) {
                DsText(text = stringResource(Res.string.otto_action_pair_again))
            }
        }
    }
}

@DsPreview
@Composable
private fun Preview() {
    OttoActionUnverifiedButtons(
        trust = OttoActionTrustItem.OtherKey,
        isSending = false,
        onPairAgain = {},
        onDecline = {},
    )
}
