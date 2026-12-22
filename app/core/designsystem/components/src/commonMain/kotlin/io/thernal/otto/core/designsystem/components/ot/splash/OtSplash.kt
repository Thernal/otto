package io.thernal.otto.core.designsystem.components.ot.splash

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.em
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import kotlin.math.max
import kotlin.math.min
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

/**
 * The phone's splash, over the app: Otto comes up, its cards behind it as a tail, and turns to its work. Nobody waits for
 * it: once it was seen and the app [isReady] it fades off what is under it and is [onDone]; a tap does so at once. [isStill]
 * (the phone asks for less motion): the whole picture alone, for a moment.
 */
@Composable
fun OtSplash(
    isReady: Boolean,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    isStill: Boolean = false,
) {
    val isReadyNow by rememberUpdatedState(isReady)
    val currentOnDone by rememberUpdatedState(onDone)
    var time by remember { mutableFloatStateOf(0f) }
    var gone by remember { mutableFloatStateOf(0f) }
    var isTapped by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (isStill) {
            time = OT_SPLASH_REST
            delay(StillFor)
            snapshotFlow { isReadyNow }.first { it }
        } else {
            var last = withFrameMillis { it }
            while (gone < 1) {
                withFrameMillis { now ->
                    // A frame that took long (the app is being drawn under it) makes it late, never jumpy.
                    val passed = min(now - last, LONGEST_FRAME).toFloat()
                    last = now
                    time += passed
                    val isSeen = isTapped || time >= OT_SPLASH_SEEN
                    val isLeaving = isReadyNow && isSeen
                    if (gone > 0 || isLeaving) {
                        gone = min(1f, gone + passed / LEAVES_IN)
                    }
                }
            }
        }
        currentOnDone()
    }

    OtSplashPicture(
        time = { time },
        modifier = modifier
            .graphicsLayer { alpha = 1 - soft(gone) }
            .pointerInput(Unit) { detectTapGestures { isTapped = true } },
    )
}

/** The splash at [time]. */
@Composable
internal fun OtSplashPicture(
    time: () -> Float,
    modifier: Modifier = Modifier,
) {
    val colors = OtTheme.colors
    val (ground, paper) = if (colors.isDark) {
        colors.background01 to colors.interactive05
    } else {
        colors.interactive01 to colors.contentOnAccent
    }
    val measurer = rememberTextMeasurer()
    val style = OtTheme.type.title.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.02).em)
    Spacer(
        modifier = modifier.fillMaxSize().drawBehind {
            val frame = otSplashFrame(time())
            drawRect(ground)
            val scale = size.height / STAGE_HEIGHT
            withTransform({
                translate(left = size.width / 2 - STAGE_MIDDLE * scale)
                scale(scaleX = scale, scaleY = scale, pivot = Offset.Zero)
            }) {
                card(at = frame.back, size = BackCard, corner = 9f, paper = paper, ground = ground)
                card(at = frame.middle, size = MiddleCard, corner = 11f, paper = paper, ground = ground)
                card(at = frame.front, size = FrontCard, corner = 13f, paper = paper, ground = ground) {
                    val eye = Path().apply {
                        moveTo(x = 0f, y = frame.eyesTop)
                        lineTo(x = 0f, y = frame.eyesBottom)
                    }
                    mark(at = frame.leftEye, path = eye, ground = ground)
                    mark(at = frame.rightEye, path = eye, ground = ground)
                    mark(at = frame.chevron, path = Chevron, ground = ground)
                    mark(at = frame.caret, path = Caret, ground = ground)
                }
            }
            name(measurer = measurer, style = style, scale = scale, color = paper.copy(alpha = frame.name))
        },
    )
}

/** One of the three cards, the ground's line round it, and what is [cut] in it. */
private fun DrawScope.card(
    at: OtSplashFrame.Card,
    size: Size,
    corner: Float,
    paper: Color,
    ground: Color,
    cut: DrawScope.() -> Unit = {},
) {
    withTransform({
        translate(left = at.x, top = at.y)
        rotate(degrees = at.tilt, pivot = Offset.Zero)
        scale(scaleX = OT_SPLASH_SCALE * at.scaleX, scaleY = OT_SPLASH_SCALE, pivot = Offset.Zero)
    }) {
        val top = Offset(x = -size.width / 2, y = -size.height / 2)
        drawRoundRect(
            color = ground,
            topLeft = top - Offset(x = LINE, y = LINE),
            size = Size(width = size.width + 2 * LINE, height = size.height + 2 * LINE),
            cornerRadius = CornerRadius(corner + LINE),
        )
        drawRoundRect(color = paper, topLeft = top, size = size, cornerRadius = CornerRadius(corner))
        cut()
    }
}

private fun DrawScope.mark(
    at: OtSplashFrame.Mark,
    path: Path,
    ground: Color,
) {
    if (!at.isShown) {
        return
    }
    withTransform({
        translate(left = at.x)
        scale(scaleX = max(THINNEST, at.scaleX), scaleY = 1f, pivot = Offset.Zero)
    }) {
        drawPath(path = path, color = ground, style = Cut)
    }
}

private fun DrawScope.name(
    measurer: TextMeasurer,
    style: TextStyle,
    scale: Float,
    color: Color,
) {
    if (color.alpha == 0f) {
        return
    }
    val text = measurer.measure(text = "Otto", style = style.copy(fontSize = (NAME_SIZE * scale).toSp()))
    drawText(
        textLayoutResult = text,
        color = color,
        topLeft = Offset(x = (size.width - text.size.width) / 2, y = NAME_LINE * scale - text.firstBaseline),
    )
}

private val BackCard = Size(width = 40f, height = 30f)
private val MiddleCard = Size(width = 56f, height = 30f)
private val FrontCard = Size(width = 72f, height = 48f)

/** Half the line between two cards: its other half lies under the card. */
private const val LINE = 3f
private val Cut = Stroke(width = 7f, cap = StrokeCap.Round, join = StrokeJoin.Round)

/** Two strokes, so that its point is as round as its ends wherever it is drawn. */
private val Chevron = Path().apply {
    moveTo(x = -5.5f, y = -10f)
    lineTo(x = 5.5f, y = 0f)
    moveTo(x = 5.5f, y = 0f)
    lineTo(x = -5.5f, y = 10f)
}
private val Caret = Path().apply {
    moveTo(x = -6f, y = 10f)
    lineTo(x = 6f, y = 10f)
}

private const val NAME_SIZE = 21f
private const val NAME_LINE = 728f

/** A mark at the head's edge: no width at all cannot be drawn. */
private const val THINNEST = 0.001f
private const val LEAVES_IN = 220f
private const val LONGEST_FRAME = 34L
private val StillFor = 400.milliseconds

@DsPreview
@Composable
private fun Preview() {
    OtSplashPicture(time = { OT_SPLASH_REST })
}
