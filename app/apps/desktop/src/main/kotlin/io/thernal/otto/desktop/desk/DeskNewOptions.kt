package io.thernal.otto.desktop.desk

import io.thernal.otto.core.designsystem.components.density.DsDensity
import androidx.compose.runtime.Composable
import io.thernal.otto.core.designsystem.components.chiprow.DsChipKey
import io.thernal.otto.core.designsystem.components.chiprow.DsChipRow
import io.thernal.otto.core.designsystem.components.icon.DsIcon
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/** The options as a row of keys above the input; the computer's stands only where there is more than one. */
@Composable
internal fun DeskNewOptions(
    chat: DeskNewAgent,
    onOpen: (DeskNewOption) -> Unit,
) {
    DsChipRow {
        DeskNewOption.entries
            .filter { it != DeskNewOption.Computer || chat.computers.size > 1 }
            .forEach { option ->
                val value = chat.valueOf(option)
                DsChipKey(
                    label = value,
                    description = "${option.title}: $value",
                    onClick = { onOpen(option) },
                    density = DsDensity.Desk,
                ) {
                    DsIcon(icon = option.icon, contentDescription = null, size = DsTheme.size.iconSm)
                }
            }
    }
}
