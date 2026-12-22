package io.thernal.otto.desktop.desk

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import io.thernal.otto.core.designsystem.components.button.DsButton
import io.thernal.otto.core.designsystem.components.button.DsButtonEmphasis
import io.thernal.otto.core.designsystem.components.button.DsButtonSize
import io.thernal.otto.core.designsystem.components.button.emphasis.quiet
import io.thernal.otto.core.designsystem.components.button.size.small
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/**
 * [content] folded to [LINES] lines when it runs longer, with "Show more" under it; open, "Show less" closes it. A
 * short [content] shows whole and has no key. The fold is not remembered.
 */
@Composable
internal fun DeskReportFold(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    var isOpen by remember { mutableStateOf(false) }
    var isLong by remember { mutableStateOf(false) }
    val limit = with(LocalDensity.current) { (DsTheme.typography.body.lineHeight.toPx() * LINES).toInt() }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(DsTheme.space.space4)) {
        Box(
            modifier = Modifier
                .clipToBounds()
                .layout { measurable, constraints ->
                    val placeable = measurable.measure(constraints)
                    val long = placeable.height > limit
                    if (long != isLong) {
                        isLong = long
                    }
                    val height = if (isOpen || !long) placeable.height else limit
                    layout(placeable.width, height) { placeable.place(0, 0) }
                },
        ) {
            content()
        }
        if (isLong) {
            DsButton(onClick = { isOpen = !isOpen }, emphasis = DsButtonEmphasis.quiet, size = DsButtonSize.small) {
                DsText(
                    text = if (isOpen) "Show less" else "Show more",
                    style = DsTheme.typography.caption.copy(fontWeight = DsTheme.typography.weights.medium),
                )
            }
        }
    }
}

private const val LINES = 8
