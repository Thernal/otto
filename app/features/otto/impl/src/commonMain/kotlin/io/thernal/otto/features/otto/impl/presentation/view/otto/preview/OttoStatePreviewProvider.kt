package io.thernal.otto.features.otto.impl.presentation.view.otto.preview

import io.thernal.otto.features.otto.impl.presentation.view.otto.contract.OttoState
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoMessageDelivery
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoMessageItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoMessageKind
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoPhase
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoStatus
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import kotlinx.collections.immutable.persistentListOf

internal class OttoStatePreviewProvider : PreviewParameterProvider<OttoState> {
    override val values: Sequence<OttoState> = sequenceOf(
        OttoState(
            status = OttoStatus(phase = OttoPhase.Idle, context = 12, lastLine = null),
            messages = persistentListOf(
                OttoMessageItem(
                    id = "1",
                    kind = OttoMessageKind.Owner,
                    text = "Regress build-i test et.",
                    time = "09:12",
                    source = "Work-Mac",
                    delivery = null,
                ),
                OttoMessageItem(
                    id = "2",
                    kind = OttoMessageKind.Otto,
                    text = "İşçini başlatdım: **6 meyar**, emulator icarəyə götürüldü.",
                    time = "09:13",
                    source = null,
                    delivery = null,
                ),
                OttoMessageItem(
                    id = "3",
                    kind = OttoMessageKind.Owner,
                    text = "Nəticə nə oldu?",
                    time = "09:40",
                    source = null,
                    delivery = OttoMessageDelivery.Sending,
                ),
            ),
            isLoaded = true,
        ),
        OttoState(isLoaded = true),
    )
}
