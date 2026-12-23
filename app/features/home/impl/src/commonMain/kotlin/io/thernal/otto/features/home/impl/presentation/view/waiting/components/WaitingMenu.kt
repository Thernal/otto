package io.thernal.otto.features.home.impl.presentation.view.waiting.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.IntOffset
import com.composables.icons.lucide.Bookmark
import com.composables.icons.lucide.BookmarkX
import com.composables.icons.lucide.CircleCheck
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pencil
import com.composables.icons.lucide.SquareTerminal
import io.thernal.otto.core.designsystem.components.ot.OtMenu
import io.thernal.otto.core.designsystem.components.ot.OtMenuItem
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import org.jetbrains.compose.resources.stringResource
import otto.features.home.impl.generated.resources.Res
import otto.features.home.impl.generated.resources.rename
import otto.features.home.impl.generated.resources.waiting_done
import otto.features.home.impl.generated.resources.waiting_open
import otto.features.home.impl.generated.resources.waiting_put_off
import otto.features.home.impl.generated.resources.waiting_take_back

/** What the menu is of: the agent [title]; [canBeDone] once it finished, [isLater] while it is put off. */
internal data class WaitingMenuState(
    val title: String,
    val canBeDone: Boolean,
    val isLater: Boolean,
)

/** What the owner can do with an agent that waits; each choice closes the menu. */
@Composable
internal fun WaitingMenu(
    state: WaitingMenuState,
    onOpen: () -> Unit,
    onDone: () -> Unit,
    onLater: (Boolean) -> Unit,
    onRename: () -> Unit,
    onDismiss: () -> Unit,
) {
    val closing = { act: () -> Unit ->
        {
            onDismiss()
            act()
        }
    }
    OtMenu(at = IntOffset.Zero, onDismiss = onDismiss, whose = state.title) {
        if (state.canBeDone) {
            OtMenuItem(
                label = stringResource(Res.string.waiting_done),
                onClick = closing(onDone),
                icon = Lucide.CircleCheck,
            )
        }
        OtMenuItem(
            label = stringResource(Res.string.waiting_open),
            onClick = closing(onOpen),
            icon = Lucide.SquareTerminal,
        )
        OtMenuItem(
            label = stringResource(
                if (state.isLater) {
                    Res.string.waiting_take_back
                } else {
                    Res.string.waiting_put_off
                },
            ),
            onClick = closing { onLater(!state.isLater) },
            icon = if (state.isLater) {
                Lucide.BookmarkX
            } else {
                Lucide.Bookmark
            },
        )
        OtMenuItem(
            label = stringResource(Res.string.rename),
            onClick = closing(onRename),
            icon = Lucide.Pencil,
        )
    }
}

@DsPreview
@Composable
private fun Preview() {
    WaitingMenu(
        state = WaitingMenuState(title = "Archive search", canBeDone = true, isLater = false),
        onOpen = {},
        onDone = {},
        onLater = {},
        onRename = {},
        onDismiss = {},
    )
}
