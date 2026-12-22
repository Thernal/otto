package io.thernal.otto.core.designsystem.components.zone.preview

import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import io.thernal.otto.core.designsystem.components.density.DsDensity

internal class DsZonePreviewProvider : PreviewParameterProvider<DsZonePreview> {
    override val values: Sequence<DsZonePreview> = sequenceOf(
        DsZonePreview(count = 4, isLit = true, density = DsDensity.Touch, isStale = false),
        DsZonePreview(count = 0, isLit = false, density = DsDensity.Touch, isStale = false),
        DsZonePreview(count = 120, isLit = true, density = DsDensity.Touch, isStale = true),
        DsZonePreview(count = null, isLit = false, density = DsDensity.Desk, isStale = false),
    )
}
