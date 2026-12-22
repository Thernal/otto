package io.thernal.otto.desktop.desk

import androidx.compose.ui.input.key.Key
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.RotateCcw
import io.thernal.otto.desktop.layout.DeskLayout

/** Settings' Layout section: the row that puts the panes back to their defaults. */
internal fun deskLayoutSection(layout: DeskLayout): DeskSettingsSection {
    return DeskSettingsSection(
        title = "Layout",
        rows = listOf(
            DeskSettingsRow(
                icon = Lucide.RotateCcw,
                title = "Reset layout",
                text = "Panes return to their default sizes; the window stays where it is",
                end = DeskChord(Key.Zero).label(),
                onClick = layout::resetLayout,
            ),
        ),
    )
}
