package io.thernal.otto.core.designsystem.components.appbar

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/**
 * The hairline that shows the top of a screen stands above its page: laid over the top of the scrolling region, it
 * fades in while [isShown] — content has gone up under the bar — and out when the page is back at its start. It takes
 * no room, so nothing moves when it comes.
 */
@Composable
fun DsScrollRule(
    isShown: Boolean,
    modifier: Modifier = Modifier,
) {
    val motion = DsTheme.motion
    val alpha = animateFloatAsState(
        targetValue = if (isShown) {
            1f
        } else {
            0f
        },
        animationSpec = if (isShown) {
            tween(durationMillis = motion.enter, easing = motion.enterEase)
        } else {
            tween(durationMillis = motion.exit, easing = motion.exitEase)
        },
        label = "rule",
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(DsTheme.borderWidth.hairline)
            .graphicsLayer { this.alpha = alpha.value }
            .background(DsTheme.colors.border01),
    )
}

@DsPreview
@Composable
private fun Preview() {
    DsScrollRule(isShown = true)
}
