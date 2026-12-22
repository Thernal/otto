package io.thernal.otto.desktop.desk

import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import io.thernal.otto.core.designsystem.components.text.DsText
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.ui.input.key.Key
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.DropdownMenu
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import com.composables.icons.lucide.CircleStop
import com.composables.icons.lucide.EllipsisVertical
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.RotateCw
import com.composables.icons.lucide.Search
import io.thernal.otto.core.designsystem.components.button.DsButtonEmphasis
import io.thernal.otto.core.designsystem.components.button.DsButtonSize
import io.thernal.otto.core.designsystem.components.button.DsIconButton
import io.thernal.otto.core.designsystem.components.button.emphasis.quiet
import io.thernal.otto.core.designsystem.components.button.size.small
import io.thernal.otto.core.designsystem.components.density.DsDensity
import io.thernal.otto.core.designsystem.components.menu.DsMenuItem
import kotlinx.coroutines.launch

/**
 * A page's head, as the design draws every desk head: the page's name in 16 medium and, when [subtitle] is given, a
 * quiet line under it (Otto's computer, the computer Load shows); [actions] at the end. No back key — the column is
 * always there — and no search: it lives in Otto's chat.
 */
@Composable
internal fun DeskTopBar(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val colors = DsTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.background01)
            .drawBehind {
                val stroke = 1.dp.toPx()
                drawLine(colors.border01, Offset(0f, size.height - stroke / 2), Offset(size.width, size.height - stroke / 2), stroke)
            }
            .height(DsTheme.frame.barTop)
            .padding(horizontal = DsTheme.space.space16),
        horizontalArrangement = Arrangement.spacedBy(DsTheme.space.space4),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            DsText(
                text = title,
                style = DsTheme.typography.heading,
                color = colors.content01,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            subtitle?.invoke()
        }
        actions()
    }
}

/** A head's quiet second line. */
@Composable
internal fun DeskHeadLine(text: String) {
    DsText(
        text = text,
        style = DsTheme.typography.caption,
        color = DsTheme.colors.content02,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/** The key at the end of Otto's head: ⋯ with stop, search and a new chat. */
@Composable
internal fun RowScope.DeskTopBarActions(
    desk: DeskState,
    actions: DeskActions,
    onSearch: () -> Unit,
    onRenew: () -> Unit,
) {
    var isMenuOpen by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Box {
        DsIconButton(
            icon = Lucide.EllipsisVertical,
            contentDescription = "More actions",
            onClick = { isMenuOpen = true },
            emphasis = DsButtonEmphasis.quiet,
            size = DsButtonSize.small,
            density = DsDensity.Desk,
            tooltip = "More actions",
        )
        DropdownMenu(expanded = isMenuOpen, onDismissRequest = { isMenuOpen = false }) {
            DeskTip(text = desk.otto.stopReason ?: "Stop Otto's turn  ${DeskChord(Key.Period).label()}") {
                DsMenuItem(
                    text = "Stop Otto's turn",
                    icon = Lucide.CircleStop,
                    onClick = {
                        isMenuOpen = false
                        scope.launch { actions.onStop() }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shortcut = DeskChord(Key.Period).label(),
                    isEnabled = desk.otto.canStop && !desk.isStopping,
                )
            }
            DsMenuItem(
                text = "Search the chat",
                icon = Lucide.Search,
                onClick = {
                    isMenuOpen = false
                    onSearch()
                },
                modifier = Modifier.fillMaxWidth(),
                shortcut = DeskChord(Key.F).label(),
            )
            DsMenuItem(
                text = "New chat — renew Otto's session",
                icon = Lucide.RotateCw,
                onClick = {
                    isMenuOpen = false
                    onRenew()
                },
                modifier = Modifier.fillMaxWidth(),
                isEnabled = !desk.isRenewing,
            )
        }
    }
}
