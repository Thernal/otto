package io.thernal.otto.desktop.desk

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.DropdownMenu
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.foundation.clickable
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Monitor
import io.thernal.otto.core.designsystem.components.icon.DsIcon
import io.thernal.otto.core.designsystem.components.menu.DsMenuItem
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/**
 * The computer Load shows, under "Load": its name, and while more than one says its budget, a chevron that opens them,
 * the shown one ticked.
 */
@Composable
internal fun DeskLoadComputer(
    load: DeskLoad,
    loads: List<DeskLoad>,
    onChoose: (String) -> Unit,
) {
    var isOpen by remember { mutableStateOf(false) }
    val canChoose = loads.size > 1
    Box {
        Row(
            modifier = if (canChoose) {
                Modifier
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable(onClickLabel = "Choose the computer") { isOpen = !isOpen }
            } else {
                Modifier
            },
            horizontalArrangement = Arrangement.spacedBy(DsTheme.space.space4),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DeskHeadLine(text = load.computers)
            if (canChoose) {
                DsIcon(icon = Lucide.ChevronDown, contentDescription = null, size = DsTheme.size.iconXs, tint = DsTheme.colors.content02)
            }
        }
        DropdownMenu(expanded = isOpen, onDismissRequest = { isOpen = false }) {
            loads.forEach { computer ->
                DsMenuItem(
                    text = computer.computers,
                    icon = if (computer.macId == load.macId) Lucide.Check else Lucide.Monitor,
                    onClick = {
                        isOpen = false
                        computer.macId?.let(onChoose)
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
