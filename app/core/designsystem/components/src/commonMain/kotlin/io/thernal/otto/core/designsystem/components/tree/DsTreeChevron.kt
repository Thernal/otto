package io.thernal.otto.core.designsystem.components.tree

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.contentDescription
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Lucide
import io.thernal.otto.core.designsystem.components.icon.DsIcon
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/** A fold's chevron: it points on, and turns down as its group opens. It describes nothing: its key does. */
@Composable
internal fun DsTreeChevron(
    isOpen: Boolean,
    modifier: Modifier = Modifier,
) {
    val turn by animateFloatAsState(
        targetValue = if (isOpen) {
            OPEN_TURN
        } else {
            0f
        },
        animationSpec = DsTheme.motion.spatial,
        label = "treeChevron",
    )

    DsIcon(
        icon = Lucide.ChevronRight,
        contentDescription = null,
        modifier = modifier.rotate(turn),
        size = DsTheme.size.iconSm,
        tint = DsTheme.colors.content02,
    )
}

private const val OPEN_TURN = 90f
