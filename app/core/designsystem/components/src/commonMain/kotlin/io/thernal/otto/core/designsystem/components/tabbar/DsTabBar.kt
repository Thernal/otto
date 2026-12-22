package io.thernal.otto.core.designsystem.components.tabbar

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import com.composables.icons.lucide.LayoutList
import com.composables.icons.lucide.ListChecks
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.MessageCircle
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/**
 * Material Expressive's short navigation bar: an app's top destinations at the foot of the screen, one [DsTabBarItem] each. It owns
 * the navigation bar inset, so nothing above it pads for it.
 *
 * Its items rise and fade in as it appears, with Material's emphasized motion, and step behind the keyboard: as the
 * keyboard rises over the bar they sink and fade with it, frame by frame, and come back as it goes. The container
 * never moves or changes size, so nothing above it jumps — a screen above consumes the bar's height as an inset and
 * pads only for the keyboard past it.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun DsTabBar(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val motion = DsTheme.motion
    val ime = WindowInsets.ime
    val appearance = remember { Animatable(initialValue = 0f) }

    LaunchedEffect(appearance) {
        appearance.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = motion.enter, easing = motion.enterEase),
        )
    }
    Box(
        modifier = modifier
            .background(DsTheme.colors.background05)
            .clipToBounds(),
    ) {
        ShortNavigationBar(
            // Read while drawing: neither the keyboard's frames nor the entrance recompose the bar.
            modifier = Modifier.graphicsLayer {
                val covered = if (size.height > 0f) {
                    (ime.getBottom(density = this) / size.height).coerceIn(minimumValue = 0f, maximumValue = 1f)
                } else {
                    0f
                }
                val shown = appearance.value * (1f - covered)
                alpha = shown
                translationY = (1f - shown) * size.height * SINK
            },
            containerColor = Color.Transparent,
            content = content,
        )
    }
}

/** How far the items sink as they go, as a share of the bar's height. */
private const val SINK = 0.5f

@DsPreview
@Composable
private fun Preview() {
    DsTabBar {
        DsTabBarItem(text = "Otto", icon = Lucide.MessageCircle, isSelected = true, onClick = {})
        DsTabBarItem(text = "Tasks", icon = Lucide.ListChecks, isSelected = false, onClick = {}, hasBadge = true)
        DsTabBarItem(text = "Sessions", icon = Lucide.LayoutList, isSelected = false, onClick = {})
    }
}
