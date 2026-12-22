package io.thernal.otto.features.otto.impl.presentation.view.otto.action.preview

import io.thernal.otto.features.otto.impl.presentation.view.otto.action.model.OttoActionItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.action.model.OttoActionPhase
import io.thernal.otto.features.otto.impl.presentation.view.otto.action.model.OttoActionTrustItem
import androidx.compose.ui.tooling.preview.PreviewParameterProvider

internal class OttoActionItemPreviewProvider : PreviewParameterProvider<OttoActionItem> {
    private val open = OttoActionPreviewData.open

    override val values: Sequence<OttoActionItem> = sequenceOf(
        open,
        open.copy(minutesLeft = 180),
        open.copy(isRunAvailable = false),
        open.copy(isScreenLockSet = false),
        open.copy(isDigestMatching = false),
        open.copy(trust = OttoActionTrustItem.NoPin),
        open.copy(trust = OttoActionTrustItem.OtherKey, kid = "Zr3Kq0bW8xN1pT5yLc7vAa"),
        open.copy(trust = OttoActionTrustItem.Unsigned, kid = null),
        open.copy(trust = OttoActionTrustItem.Forged),
        open.copy(phase = OttoActionPhase.Running, minutesLeft = 0),
        open.copy(phase = OttoActionPhase.Done, minutesLeft = 0, exitCode = 0, output = "tagged 2.4.0\n"),
        open.copy(
            phase = OttoActionPhase.Failed,
            minutesLeft = 0,
            exitCode = 1,
            output = "fatal: tag '2.4.0' already exists\n",
        ),
        open.copy(phase = OttoActionPhase.Declined, minutesLeft = 0),
        open.copy(phase = OttoActionPhase.Expired, minutesLeft = 0, error = "not run within its 30 minutes"),
    )
}
