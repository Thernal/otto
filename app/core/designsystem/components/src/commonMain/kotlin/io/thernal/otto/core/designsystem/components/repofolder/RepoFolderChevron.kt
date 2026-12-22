package io.thernal.otto.core.designsystem.components.repofolder

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.Lucide
import io.thernal.otto.core.designsystem.components.icon.DsIcon
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/** A folder's chevron after its count: it points down while the folder is folded and turns up as it opens. */
@Composable
internal fun RepoFolderChevron(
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
        label = "repoFolderChevron",
    )

    DsIcon(
        icon = Lucide.ChevronDown,
        contentDescription = null,
        modifier = modifier.rotate(turn),
        size = DsTheme.size.iconSm,
        tint = DsTheme.colors.content02,
    )
}

private const val OPEN_TURN = 180f
