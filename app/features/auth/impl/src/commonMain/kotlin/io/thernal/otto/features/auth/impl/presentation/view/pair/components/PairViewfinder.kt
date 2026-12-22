package io.thernal.otto.features.auth.impl.presentation.view.pair.components

import otto.features.auth.impl.generated.resources.Res
import otto.features.auth.impl.generated.resources.auth_pair_scanner
import otto.features.auth.impl.generated.resources.auth_pair_scanner_hint
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import com.composables.icons.lucide.Laptop
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.QrCode
import io.thernal.otto.core.designsystem.components.icon.DsIcon
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import org.jetbrains.compose.resources.stringResource

/**
 * The square the camera fills, dark in both schemes, with the frame's corners and a sweeping line in the
 * signal. [isLive]: the camera is allowed; until then the square shows a ghost of a QR code.
 */
@Composable
internal fun PairViewfinder(
    isLive: Boolean,
    onScan: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = DsTheme.colors
    val space = DsTheme.space
    val shape = DsTheme.rounding.radiusLg
    val signal = colors.interactive01
    val cornerLength = space.space32
    val cornerThickness = space.space6
    val lineThickness = DsTheme.borderWidth.focus
    val description = stringResource(Res.string.auth_pair_scanner)
    val sweep = rememberInfiniteTransition().animateFloat(
        initialValue = SWEEP_FROM,
        targetValue = SWEEP_TO,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = DsTheme.motion.sweep, easing = DsTheme.motion.ease),
            repeatMode = RepeatMode.Reverse,
        ),
    )

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(space.space12),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .background(color = colors.content04, shape = shape)
                .clip(shape)
                .semantics { contentDescription = description }
                .drawWithContent {
                    drawContent()
                    drawCorners(color = signal, length = cornerLength, thickness = cornerThickness)
                    drawSweep(color = signal, position = sweep, thickness = lineThickness)
                },
            contentAlignment = Alignment.Center,
        ) {
            DsIcon(
                icon = Lucide.QrCode,
                contentDescription = null,
                modifier = Modifier
                    .fillMaxSize(GHOST_SIZE)
                    .alpha(DsTheme.metrics.opacityGhost),
                tint = colors.background04,
                stroke = DsTheme.stroke.iconLight,
            )
            if (isLive && !LocalInspectionMode.current) {
                QrCamera(onScan = onScan, modifier = Modifier.matchParentSize())
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(
                space = space.space6,
                alignment = Alignment.CenterHorizontally,
            ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DsIcon(icon = Lucide.Laptop, contentDescription = null, size = DsTheme.size.iconSm, tint = colors.content02)
            DsText(
                text = stringResource(Res.string.auth_pair_scanner_hint),
                style = DsTheme.typography.label,
                color = colors.content02,
                textAlign = TextAlign.Center,
            )
        }
    }
}

private fun DrawScope.drawCorners(
    color: Color,
    length: Dp,
    thickness: Dp,
) {
    val long = length.toPx()
    val thick = thickness.toPx()
    val left = size.width * FRAME_INSET
    val top = size.height * FRAME_INSET
    val right = size.width - left
    val bottom = size.height - top
    val across = Size(width = long, height = thick)
    val down = Size(width = thick, height = long)
    drawRect(color = color, topLeft = Offset(x = left, y = top), size = across)
    drawRect(color = color, topLeft = Offset(x = left, y = top), size = down)
    drawRect(color = color, topLeft = Offset(x = right - long, y = top), size = across)
    drawRect(color = color, topLeft = Offset(x = right - thick, y = top), size = down)
    drawRect(color = color, topLeft = Offset(x = left, y = bottom - thick), size = across)
    drawRect(color = color, topLeft = Offset(x = left, y = bottom - long), size = down)
    drawRect(color = color, topLeft = Offset(x = right - long, y = bottom - thick), size = across)
    drawRect(color = color, topLeft = Offset(x = right - thick, y = bottom - long), size = down)
}

private fun DrawScope.drawSweep(
    color: Color,
    position: State<Float>,
    thickness: Dp,
) {
    val inset = size.width * LINE_INSET
    drawRect(
        color = color,
        topLeft = Offset(x = inset, y = size.height * position.value),
        size = Size(width = size.width - inset * 2, height = thickness.toPx()),
    )
}

// The design's scanner (scanner.css): the frame 18% in from each edge, the line 22% in from the sides and
// sweeping between 30% and 70% of the height, the ghost QR at 40% of the square.
private const val FRAME_INSET = 0.18f
private const val LINE_INSET = 0.22f
private const val SWEEP_FROM = 0.3f
private const val SWEEP_TO = 0.7f
private const val GHOST_SIZE = 0.4f

@DsPreview
@Composable
private fun Preview() {
    PairViewfinder(isLive = true, onScan = {})
}
