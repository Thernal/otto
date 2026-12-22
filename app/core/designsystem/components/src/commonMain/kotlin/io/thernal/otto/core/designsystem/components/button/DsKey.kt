package io.thernal.otto.core.designsystem.components.button

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import io.thernal.otto.core.designsystem.components.text.LocalContentColor
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/**
 * The body every button shares, as Material draws a button: its container, the ripple and state layer of a
 * press, and Material's disabled look (the container and content at low opacity).
 */
@Composable
internal fun DsKey(
    onClick: () -> Unit,
    emphasis: DsButtonEmphasis,
    shape: Shape,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val disabled = MaterialTheme.colorScheme.onSurface
    val container = when {
        emphasis.isFlat -> Color.Transparent
        enabled -> emphasis.background
        else -> disabled.copy(alpha = DISABLED_CONTAINER)
    }
    val contentColor = if (enabled) {
        emphasis.content
    } else {
        disabled.copy(alpha = DISABLED_CONTENT)
    }
    val cursor = if (enabled) {
        PointerIcon.Hand
    } else {
        PointerIcon.Default
    }
    Surface(
        onClick = onClick,
        modifier = modifier.pointerHoverIcon(cursor),
        enabled = enabled,
        shape = shape,
        color = container,
        contentColor = contentColor,
        border = emphasis.border.takeIf { it != Color.Transparent }?.let {
            BorderStroke(width = DsTheme.borderWidth.hairline, color = it)
        },
    ) {
        CompositionLocalProvider(LocalContentColor provides contentColor) {
            Box(contentAlignment = Alignment.Center, content = content)
        }
    }
}

private const val DISABLED_CONTAINER = 0.12f
private const val DISABLED_CONTENT = 0.38f
