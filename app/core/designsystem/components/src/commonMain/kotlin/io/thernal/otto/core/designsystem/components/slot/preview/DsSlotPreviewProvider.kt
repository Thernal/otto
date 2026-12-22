package io.thernal.otto.core.designsystem.components.slot.preview

import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import io.thernal.otto.core.designsystem.components.density.DsDensity

internal class DsSlotPreviewProvider : PreviewParameterProvider<DsSlotPreview> {
    override val values: Sequence<DsSlotPreview> = sequenceOf(
        DsSlotPreview(name = "Android", holder = "Shopfront", huePlace = 0, age = "16m", waiting = 1),
        DsSlotPreview(name = "iOS", holder = null, huePlace = null, age = "", waiting = 0),
        DsSlotPreview(name = "Build", holder = "Otto app", huePlace = 3, age = "3m", waiting = 120),
        DsSlotPreview(
            name = "Android",
            holder = "Shopfront — release candidate 2.4.0-rc.3 for the internal track",
            huePlace = 0,
            age = "12d",
            waiting = 12,
        ),
        DsSlotPreview(
            name = "Android",
            holder = "Shopfront",
            huePlace = 0,
            age = "16m",
            waiting = 1,
            density = DsDensity.Desk,
        ),
        DsSlotPreview(name = "iOS", holder = null, huePlace = null, age = "", waiting = 0, density = DsDensity.Desk),
    )
}
