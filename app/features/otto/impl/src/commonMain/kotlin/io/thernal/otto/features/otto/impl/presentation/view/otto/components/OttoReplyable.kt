package io.thernal.otto.features.otto.impl.presentation.view.otto.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import otto.features.otto.impl.generated.resources.Res
import otto.features.otto.impl.generated.resources.otto_copy
import otto.features.otto.impl.generated.resources.otto_reply
import com.composables.icons.lucide.Copy
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Reply
import io.thernal.otto.core.designsystem.components.clipboard.rememberDsCopyText
import io.thernal.otto.core.designsystem.components.menu.DsMenuItem
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import io.thernal.otto.core.designsystem.overlay.api.domain.placement.OverlayPlacement
import io.thernal.otto.core.designsystem.overlay.api.presentation.dropdown.OverlayDropdown
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

/**
 * A message that can be answered: a long press on it, out of its words (the words are selected there, and the
 * selection's menu offers Reply), opens a small menu — Reply, Copy of [text] — and a swipe to the right, [SWIPE] far,
 * answers it whole. [isHighlighted] lights it for a moment: the quote that led here.
 */
@Composable
internal fun OttoReplyable(
    text: String,
    isHighlighted: Boolean,
    onReply: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    var isOpen by remember { mutableStateOf(false) }
    var drag by remember { mutableFloatStateOf(0f) }
    val swipe = with(LocalDensity.current) { SWIPE.toPx() }
    val copy = rememberDsCopyText()
    val light by animateColorAsState(
        targetValue = if (isHighlighted) {
            DsTheme.colors.overlay02
        } else {
            Color.Transparent
        },
        animationSpec = tween(durationMillis = DsTheme.motion.enter),
    )

    OverlayDropdown(
        isExpanded = isOpen,
        onExpandedChange = { isExpanded -> isOpen = isExpanded },
        menuContent = {
            Column(modifier = Modifier.width(IntrinsicSize.Max).padding(vertical = DsTheme.space.space4)) {
                DsMenuItem(
                    text = stringResource(Res.string.otto_reply),
                    icon = Lucide.Reply,
                    onClick = {
                        isOpen = false
                        onReply()
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                DsMenuItem(
                    text = stringResource(Res.string.otto_copy),
                    icon = Lucide.Copy,
                    onClick = {
                        isOpen = false
                        copy(text)
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        modifier = modifier,
        placement = OverlayPlacement.BottomStart,
        isWidthMatchingAnchor = false,
        isToggledByAnchor = false,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(x = drag.roundToInt(), y = 0) }
                .background(color = light, shape = DsTheme.rounding.radiusSm)
                .pointerInput(Unit) { detectTapGestures(onLongPress = { isOpen = true }) }
                .pointerInput(swipe) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            if (drag >= swipe) {
                                onReply()
                            }
                            drag = 0f
                        },
                        onDragCancel = { drag = 0f },
                        onHorizontalDrag = { _, delta -> drag = (drag + delta).coerceIn(0f, swipe * 2) },
                    )
                },
        ) {
            content()
        }
    }
}

private val SWIPE = 56.dp
