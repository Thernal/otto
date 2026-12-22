package io.thernal.otto.core.designsystem.components.button.size

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import io.thernal.otto.core.designsystem.components.button.DsButtonSize
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

val DsButtonSize.Companion.large: DsButtonSize
    @Composable get() {
        return DsButtonSize(
            minHeight = DsTheme.size.key,
            padding = PaddingValues(horizontal = DsTheme.space.space24, vertical = DsTheme.space.space8),
            textStyle = DsTheme.typography.bodyLg,
            side = DsTheme.size.key,
            icon = DsTheme.size.iconLg,
            iconStroke = DsTheme.stroke.iconHeavy,
        )
    }
