package io.thernal.otto.features.otto.impl.presentation.view.otto.action.preview

import io.thernal.otto.features.otto.impl.presentation.view.otto.action.model.OttoActionBlockItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.action.model.OttoActionOutcomeItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.action.model.OttoActionSheetItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.action.model.OttoActionTrustItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.components.OttoActionSheetState
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.persistentSetOf

internal class OttoActionSheetStatePreviewProvider : PreviewParameterProvider<OttoActionSheetState> {
    private val card = OttoActionPreviewData.open
    private val empty = OttoActionSheetItem(
        actionId = card.id,
        digest = "6ba2",
        values = persistentMapOf(),
        invalid = persistentSetOf("version", "notes"),
        isSending = false,
        outcome = null,
    )
    private val filled = empty.copy(
        values = persistentMapOf("version" to "2.4.0", "notes" to "Fixes"),
        invalid = persistentSetOf(),
    )

    override val values: Sequence<OttoActionSheetState> = sequenceOf(
        OttoActionSheetState(card = card, sheet = empty),
        OttoActionSheetState(card = card, sheet = filled),
        OttoActionSheetState(card = card, sheet = filled.copy(isSending = true)),
        OttoActionSheetState(card = card, sheet = filled.copy(outcome = OttoActionOutcomeItem.Taken)),
        OttoActionSheetState(
            card = card,
            sheet = filled.copy(outcome = OttoActionOutcomeItem.Refused(error = "the card is not open")),
        ),
        OttoActionSheetState(
            card = card,
            sheet = filled.copy(outcome = OttoActionOutcomeItem.Blocked(reason = OttoActionBlockItem.Changed)),
        ),
        OttoActionSheetState(
            card = card.copy(run = OttoActionPreviewData.scriptRun, inputs = persistentListOf()),
            sheet = filled,
        ),
        OttoActionSheetState(card = card.copy(trust = OttoActionTrustItem.NoPin), sheet = empty),
        OttoActionSheetState(card = card.copy(trust = OttoActionTrustItem.Forged), sheet = empty),
        OttoActionSheetState(
            card = card.copy(trust = OttoActionTrustItem.Unsigned, kid = null),
            sheet = empty.copy(outcome = OttoActionOutcomeItem.Taken),
        ),
    )
}
