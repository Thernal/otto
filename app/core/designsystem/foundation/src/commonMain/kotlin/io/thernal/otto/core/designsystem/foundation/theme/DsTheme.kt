package io.thernal.otto.core.designsystem.foundation.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import io.thernal.otto.core.designsystem.foundation.color.DsColors
import io.thernal.otto.core.designsystem.foundation.color.LocalDsColors
import io.thernal.otto.core.designsystem.foundation.dimension.DsBorderWidth
import io.thernal.otto.core.designsystem.foundation.dimension.DsElevation
import io.thernal.otto.core.designsystem.foundation.dimension.DsFrame
import io.thernal.otto.core.designsystem.foundation.dimension.DsMetrics
import io.thernal.otto.core.designsystem.foundation.dimension.DsSize
import io.thernal.otto.core.designsystem.foundation.dimension.DsSpace
import io.thernal.otto.core.designsystem.foundation.motion.DsMotion
import io.thernal.otto.core.designsystem.foundation.shape.DsRounding
import io.thernal.otto.core.designsystem.foundation.shape.DsStroke
import io.thernal.otto.core.designsystem.foundation.typography.DsTypography
import io.thernal.otto.core.designsystem.foundation.typography.LocalDsTypography

object DsTheme {
    val colors: DsColors
        @Composable
        @ReadOnlyComposable
        get() = LocalDsColors.current

    val typography: DsTypography
        @Composable
        @ReadOnlyComposable
        get() = LocalDsTypography.current

    val space: DsSpace = DsSpace()

    val size: DsSize = DsSize()

    val borderWidth: DsBorderWidth = DsBorderWidth()

    val elevation: DsElevation = DsElevation()

    val rounding: DsRounding = DsRounding()

    val stroke: DsStroke = DsStroke()

    val motion: DsMotion = DsMotion()

    val metrics: DsMetrics = DsMetrics()

    val frame: DsFrame = DsFrame()
}
