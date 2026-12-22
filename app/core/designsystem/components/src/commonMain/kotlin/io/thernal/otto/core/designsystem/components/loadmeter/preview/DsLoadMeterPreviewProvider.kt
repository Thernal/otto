package io.thernal.otto.core.designsystem.components.loadmeter.preview

import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import io.thernal.otto.core.designsystem.components.loadmeter.DsLoadSegment
import io.thernal.otto.core.designsystem.components.loadmeter.DsLoadWeight
import kotlinx.collections.immutable.persistentListOf

internal class DsLoadMeterPreviewProvider : PreviewParameterProvider<DsLoadMeterPreview> {
    private val inBudget = persistentListOf(
        DsLoadSegment(points = 3, weight = DsLoadWeight.Heavy),
        DsLoadSegment(points = 2, weight = DsLoadWeight.Normal),
        DsLoadSegment(points = 1, weight = DsLoadWeight.Light),
    )

    override val values: Sequence<DsLoadMeterPreview> = sequenceOf(
        DsLoadMeterPreview(segments = inBudget),
        DsLoadMeterPreview(
            segments = inBudget.adding(DsLoadSegment(points = 3, weight = DsLoadWeight.Heavy)),
            isWide = true,
        ),
        DsLoadMeterPreview(segments = persistentListOf()),
    )
}
