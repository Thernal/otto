package io.thernal.otto.desktop.swipe

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext

/**
 * The page under two fingers' swipe: it follows them a little and its edge lights up with the pull, whole where letting
 * go goes. The page left fades where it stands and the one gone to settles in. A terminal is Swing's and takes no
 * transparency, so the fade is the page's ground drawn over it.
 */
@Composable
fun SwipeFrame(
    swipe: PageSwipe,
    canGoBack: Boolean,
    canGoForward: Boolean,
    onGo: (isBack: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val travel = remember { Animatable(0f) }
    val cover = remember { Animatable(0f) }
    var settleFrom by remember { mutableFloatStateOf(0f) }
    val go by rememberUpdatedState(onGo)
    LaunchedEffect(swipe) {
        swipe.moves.collectLatest { move ->
            when (move) {
                is SwipeMove.Pull -> {
                    cover.snapTo(0f)
                    travel.snapTo(move.travel)
                }
                is SwipeMove.Return -> travel.animateTo(0f, tween(RETURN_MS, easing = Ease))
                is SwipeMove.Go -> {
                    val isStill = swipe.isMotionReduced()
                    // The next swipe may begin at any moment, and what was let go still goes.
                    withContext(NonCancellable) {
                        settleFrom = 0f
                        if (!isStill) cover.animateTo(1f, tween(OUT_MS, easing = LinearEasing))
                        go(move.isBack)
                        travel.snapTo(0f)
                    }
                    settleFrom = if (move.isBack) -SETTLE_FROM else SETTLE_FROM
                    cover.animateTo(0f, tween(IN_MS, easing = Decelerate))
                }
                SwipeMove.Hold, SwipeMove.Pass -> Unit
            }
        }
    }
    val density = LocalDensity.current.density
    val windowHeight = LocalWindowInfo.current.containerSize.height
    var bounds by remember { mutableStateOf(Rect.Zero) }
    val reach = SwipeReach(
        left = bounds.left / density,
        top = bounds.top / density,
        right = bounds.right / density,
        bottom = bounds.bottom / density,
        windowHeight = windowHeight / density,
        canGoBack = canGoBack,
        canGoForward = canGoForward,
    )
    SideEffect { swipe.reach = reach }
    val ground = OtTheme.colors.background02
    val light = OtTheme.colors.interactive01
    Box(modifier.clipToBounds().onGloballyPositioned { bounds = it.boundsInWindow() }) {
        Box(Modifier.fillMaxSize().offset { IntOffset(((follow(travel.value) + settleFrom * cover.value) * this.density).roundToInt(), 0) }) {
            content()
        }
        Canvas(Modifier.fillMaxSize()) {
            if (cover.value > 0f) drawRect(ground, alpha = cover.value)
            if (travel.value != 0f) drawPull(color = light, travel = travel.value, alpha = 1f - cover.value)
        }
    }
}

/** How far the page goes with the fingers' [travel]: less and less, [MOST] points at the end. */
private fun follow(travel: Float): Float = sign(travel) * MOST * (1f - exp(-abs(travel) / (SwipeSteps.POINT * RESISTANCE)))

/** The light at the edge the page is pulled from: it grows from its middle, whole and glowing where letting go goes. */
private fun DrawScope.drawPull(
    color: Color,
    travel: Float,
    alpha: Float,
) {
    val share = (abs(travel) / SwipeSteps.POINT).coerceAtMost(1f)
    val height = (size.height - EDGE_INSET.toPx() * 2) * share
    val strip = { width: Float, strength: Float ->
        val gap = EDGE_GAP.toPx() + (EDGE_WIDTH.toPx() - width) / 2
        drawRoundRect(
            color = color,
            topLeft = Offset(x = if (travel > 0f) gap else size.width - gap - width, y = (size.height - height) / 2),
            size = Size(width, height),
            cornerRadius = CornerRadius(width / 2),
            alpha = strength * alpha,
        )
    }
    if (share >= 1f) strip(GLOW_WIDTH.toPx(), GLOW_ALPHA)
    strip(EDGE_WIDTH.toPx(), LIGHT_LEAST + (1f - LIGHT_LEAST) * share)
}

private const val MOST = 20f
private const val RESISTANCE = 0.75f
private const val SETTLE_FROM = 8f
private const val OUT_MS = 50
private const val IN_MS = 180
private const val RETURN_MS = 200
private const val LIGHT_LEAST = 0.25f
private const val GLOW_ALPHA = 0.3f
private val EDGE_WIDTH = 3.dp
private val GLOW_WIDTH = 9.dp
private val EDGE_GAP = 2.dp
private val EDGE_INSET = 12.dp
private val Ease = CubicBezierEasing(0.25f, 0.1f, 0.25f, 1f)
private val Decelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
