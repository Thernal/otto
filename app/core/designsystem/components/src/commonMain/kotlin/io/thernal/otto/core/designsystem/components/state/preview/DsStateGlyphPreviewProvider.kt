package io.thernal.otto.core.designsystem.components.state.preview

import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import androidx.compose.ui.unit.Dp
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

internal class DsStateGlyphPreviewProvider : PreviewParameterProvider<Dp> {
    override val values: Sequence<Dp> = sequenceOf(DsTheme.frame.glyph, DsTheme.frame.glyphSmall)
}
