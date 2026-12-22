package io.thernal.otto.core.designsystem.components.button.size

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import io.thernal.otto.core.designsystem.components.button.DsButtonSize
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

val DsButtonSize.Companion.small: DsButtonSize
    @Composable get() {
        return DsButtonSize(
            minHeight = DsTheme.size.targetMin,
            padding = PaddingValues(horizontal = DsTheme.space.space16, vertical = DsTheme.space.space4),
            textStyle = DsTheme.typography.label,
            side = DsTheme.size.targetMin,
            icon = DsTheme.size.iconMd,
            iconStroke = DsTheme.stroke.icon,
        )
    }
