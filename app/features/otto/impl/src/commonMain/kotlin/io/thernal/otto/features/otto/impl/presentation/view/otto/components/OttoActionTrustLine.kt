package io.thernal.otto.features.otto.impl.presentation.view.otto.components

import io.thernal.otto.features.otto.impl.presentation.view.otto.action.model.OttoActionItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.action.model.OttoActionTrustItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.action.preview.OttoActionUnverifiedPreviewProvider
import otto.features.otto.impl.generated.resources.Res
import otto.features.otto.impl.generated.resources.otto_action_trust_forged
import otto.features.otto.impl.generated.resources.otto_action_trust_no_pin
import otto.features.otto.impl.generated.resources.otto_action_trust_other_key
import otto.features.otto.impl.generated.resources.otto_action_trust_unsigned
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewParameter
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import org.jetbrains.compose.resources.stringResource

/** Why the phone cannot vouch for a card as [mac]'s, in one line; nothing for a verified one. */
@Composable
internal fun OttoActionTrustLine(
    trust: OttoActionTrustItem,
    mac: String,
    modifier: Modifier = Modifier,
) {
    val colors = DsTheme.colors
    val (text, color) = when (trust) {
        OttoActionTrustItem.Verified -> return
        OttoActionTrustItem.NoPin -> stringResource(Res.string.otto_action_trust_no_pin, mac) to colors.attention
        OttoActionTrustItem.OtherKey -> stringResource(Res.string.otto_action_trust_other_key, mac) to colors.attention
        OttoActionTrustItem.Unsigned -> stringResource(Res.string.otto_action_trust_unsigned, mac) to colors.content02
        OttoActionTrustItem.Forged -> stringResource(Res.string.otto_action_trust_forged, mac) to colors.danger
    }
    DsText(text = text, modifier = modifier, style = DsTheme.typography.caption, color = color)
}

@DsPreview
@Composable
private fun Preview(@PreviewParameter(OttoActionUnverifiedPreviewProvider::class) card: OttoActionItem) {
    OttoActionTrustLine(trust = card.trust, mac = card.mac)
}
