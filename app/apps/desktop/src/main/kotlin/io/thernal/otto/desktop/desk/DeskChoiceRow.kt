package io.thernal.otto.desktop.desk

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import io.thernal.otto.core.designsystem.components.settingrow.DsSettingRow
import io.thernal.otto.core.designsystem.components.text.DsText

/** A setting with one of [options] ([value] to label): the row shows the chosen one, a press opens the list. */
@Composable
internal fun DeskChoiceRow(
    icon: ImageVector,
    title: String,
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit,
) {
    var isOpen by remember { mutableStateOf(false) }
    Box {
        DsSettingRow(
            icon = icon,
            title = title,
            value = options.firstOrNull { it.first == selected }?.second ?: selected,
            onClick = { isOpen = true },
        )
        DropdownMenu(expanded = isOpen, onDismissRequest = { isOpen = false }) {
            options.forEach { (value, label) ->
                DropdownMenuItem(
                    text = { DsText(text = label) },
                    onClick = {
                        isOpen = false
                        onSelect(value)
                    },
                )
            }
        }
    }
}
