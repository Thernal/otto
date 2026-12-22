package io.thernal.otto.desktop.desk

import io.thernal.otto.core.designsystem.components.density.DsDensity
import androidx.compose.runtime.Composable
import io.thernal.otto.core.designsystem.components.slashmenu.DsSlashItem
import io.thernal.otto.core.designsystem.components.slashmenu.DsSlashMenu
import kotlinx.collections.immutable.toImmutableList

/** The "/" menu while the draft starts a command: each option and what it is set to. */
@Composable
internal fun DeskNewSlashMenu(
    chat: DeskNewAgent,
    selected: Int,
    onSelect: (Int) -> Unit,
) {
    DsSlashMenu(
        items = chat.slashOptions
            .map { DsSlashItem(icon = it.icon, command = it.command, value = chat.valueOf(it)) }
            .toImmutableList(),
        selected = selected,
        description = "Options",
        onSelect = onSelect,
        density = DsDensity.Desk,
    )
}
