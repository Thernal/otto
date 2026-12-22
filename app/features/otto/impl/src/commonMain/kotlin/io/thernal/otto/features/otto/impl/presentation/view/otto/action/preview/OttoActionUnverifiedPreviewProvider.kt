package io.thernal.otto.features.otto.impl.presentation.view.otto.action.preview

import io.thernal.otto.features.otto.impl.presentation.view.otto.action.model.OttoActionItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.action.model.OttoActionTrustItem
import androidx.compose.ui.tooling.preview.PreviewParameterProvider

/** An open card for each way the phone cannot vouch for it, and one on a phone that runs no cards. */
internal class OttoActionUnverifiedPreviewProvider : PreviewParameterProvider<OttoActionItem> {
    private val open = OttoActionPreviewData.open

    override val values: Sequence<OttoActionItem> = sequenceOf(
        open.copy(trust = OttoActionTrustItem.NoPin),
        open.copy(trust = OttoActionTrustItem.OtherKey, kid = "Zr3Kq0bW8xN1pT5yLc7vAa"),
        open.copy(trust = OttoActionTrustItem.Unsigned, kid = null),
        open.copy(trust = OttoActionTrustItem.Forged),
        open.copy(trust = OttoActionTrustItem.NoPin, isRunAvailable = false),
    )
}
