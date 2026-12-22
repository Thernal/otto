package io.thernal.otto.core.designsystem.components.topbar

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Briefcase
import com.composables.icons.lucide.Ellipsis
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Monitor
import com.composables.icons.lucide.Search
import io.thernal.otto.core.designsystem.components.button.DsButtonEmphasis
import io.thernal.otto.core.designsystem.components.button.DsButtonSize
import io.thernal.otto.core.designsystem.components.button.DsIconButton
import io.thernal.otto.core.designsystem.components.button.emphasis.quiet
import io.thernal.otto.core.designsystem.components.button.size.small
import io.thernal.otto.core.designsystem.components.density.DsDensity
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.components.topbar.preview.DsTopBarPreviewProvider
import io.thernal.otto.core.designsystem.foundation.dimension.withFontScale
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/**
 * The top bar of a screen, 64 dp high (and the status bar's inset above it on a touch screen; on a desk a hairline
 * under it): an optional [navigation] key, an optional [leading] mark before the [title] (a state glyph), the
 * [title] in one line with an ellipsis, and [actions] at the end — the fixed-width chips and keys that never move.
 */
@Composable
fun DsTopBar(
    title: String,
    modifier: Modifier = Modifier,
    density: DsDensity = DsDensity.Touch,
    navigation: (@Composable () -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val colors = DsTheme.colors
    val typography = DsTheme.typography
    val space = DsTheme.space
    val isTouch = density == DsDensity.Touch
    val divider = colors.border01
    val dividerWidth = DsTheme.borderWidth.hairline
    val inset = if (isTouch) {
        Modifier.windowInsetsPadding(WindowInsets.statusBars)
    } else {
        Modifier
    }
    val titleStyle = if (isTouch) {
        typography.title
    } else {
        typography.heading
    }
    val barInset = if (isTouch) {
        space.space4
    } else {
        space.space16
    }
    val titleStart = when {
        !isTouch -> 0.dp
        navigation != null -> space.space4
        else -> space.space12
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.background01)
            .drawBehind {
                if (!isTouch) {
                    val stroke = dividerWidth.toPx()
                    drawLine(
                        color = divider,
                        start = Offset(x = 0f, y = size.height - stroke / 2),
                        end = Offset(x = size.width, y = size.height - stroke / 2),
                        strokeWidth = stroke,
                    )
                }
            }
            .then(inset)
            .height(DsTheme.frame.barTop.withFontScale())
            .padding(horizontal = barInset),
        horizontalArrangement = Arrangement.spacedBy(space.space4),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        navigation?.invoke()
        Row(
            modifier = Modifier
                .weight(1f)
                .padding(start = titleStart)
                .semantics { heading() },
            horizontalArrangement = Arrangement.spacedBy(space.space8),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            leading?.invoke()
            DsText(
                text = title,
                modifier = Modifier.weight(weight = 1f, fill = false),
                style = titleStyle,
                color = colors.content01,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        actions()
    }
}

@DsPreview
@Composable
private fun Preview(@PreviewParameter(DsTopBarPreviewProvider::class) density: DsDensity) {
    DsTopBar(
        title = "Home",
        density = density,
        actions = {
            DsModeChip(icon = Lucide.Briefcase, label = "Work", description = "Work profile — its own chat with Otto")
            DsMacSlot(isOnline = true, age = "", onlineIcon = Lucide.Monitor, description = "home-mac — online")
            DsIconButton(
                icon = Lucide.Search,
                contentDescription = "Search",
                onClick = {},
                emphasis = DsButtonEmphasis.quiet,
                size = DsButtonSize.small,
                density = density,
            )
            DsIconButton(
                icon = Lucide.Ellipsis,
                contentDescription = "More",
                onClick = {},
                emphasis = DsButtonEmphasis.quiet,
                size = DsButtonSize.small,
                density = density,
            )
        },
    )
}
