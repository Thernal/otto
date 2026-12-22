package io.thernal.otto.core.designsystem.components.badge.preview

import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import io.thernal.otto.core.designsystem.components.badge.DsBadgeTone

internal class DsBadgePreviewProvider : PreviewParameterProvider<DsBadgeTone> {
    override val values: Sequence<DsBadgeTone> = sequenceOf(DsBadgeTone.Quiet, DsBadgeTone.Attention)
}
