package io.thernal.otto.core.designsystem.components.tag.preview

import androidx.compose.ui.tooling.preview.PreviewParameterProvider

internal class DsTagPreviewProvider : PreviewParameterProvider<String> {
    override val values: Sequence<String> = sequenceOf(
        "Shopfront",
        "Shopfront — release candidate 2.4.0-rc.3 for the internal track",
    )
}
