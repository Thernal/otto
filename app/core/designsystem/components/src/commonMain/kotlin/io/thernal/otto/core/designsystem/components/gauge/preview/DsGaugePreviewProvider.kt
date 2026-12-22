package io.thernal.otto.core.designsystem.components.gauge.preview

import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import io.thernal.otto.core.designsystem.components.density.DsDensity

internal class DsGaugePreviewProvider : PreviewParameterProvider<DsGaugePreview> {
    override val values: Sequence<DsGaugePreview> = sequenceOf(
        DsGaugePreview(name = "personal", number = "72%", fiveLeft = 0.72f, weekLeft = 0.41f, reset = "2h"),
        DsGaugePreview(name = "work", number = "0%", fiveLeft = 0f, weekLeft = 0.22f, reset = "1h", isOut = true),
        DsGaugePreview(name = "lab", number = "100%", fiveLeft = 1f, weekLeft = 0.97f, reset = "—"),
        DsGaugePreview(
            name = "personal-account-2026",
            number = "72%",
            fiveLeft = 0.72f,
            weekLeft = 0.41f,
            reset = "23h",
        ),
        DsGaugePreview(
            name = "client",
            number = "18%",
            fiveLeft = 0.18f,
            weekLeft = 0.63f,
            reset = "47m",
            density = DsDensity.Desk,
        ),
        DsGaugePreview(
            name = "personal-account-2026",
            number = "72%",
            fiveLeft = 0.72f,
            weekLeft = 0.41f,
            reset = "23h",
            density = DsDensity.Desk,
        ),
    )
}
