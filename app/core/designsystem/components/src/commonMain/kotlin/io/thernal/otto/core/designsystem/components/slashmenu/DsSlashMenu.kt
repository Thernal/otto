package io.thernal.otto.core.designsystem.components.slashmenu

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.composables.icons.lucide.Folder
import com.composables.icons.lucide.GitBranch
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Sparkles
import com.composables.icons.lucide.User
import io.thernal.otto.core.designsystem.components.density.DsDensity
import io.thernal.otto.core.designsystem.components.modifier.risingPanel
import io.thernal.otto.core.designsystem.foundation.theme.DsAccentsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/**
 * The options "/" opens over a new agent's input, rising from it: each [items] row is a command and its value now,
 * [selected] the highlighted one. [description] names the menu. A long list scrolls.
 */
@Composable
fun DsSlashMenu(
    items: ImmutableList<DsSlashItem>,
    selected: Int,
    description: String,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    density: DsDensity = DsDensity.Touch,
) {
    val space = DsTheme.space

    Column(
        modifier = modifier
            .fillMaxWidth()
            .risingPanel()
            .heightIn(max = DsTheme.size.sheetMax)
            .verticalScroll(rememberScrollState())
            .padding(start = space.space8, top = space.space12, end = space.space8, bottom = space.space4)
            .selectableGroup()
            .semantics { contentDescription = description },
    ) {
        items.forEachIndexed { index, item ->
            SlashMenuRow(
                item = item,
                isSelected = index == selected,
                onClick = { onSelect(index) },
                density = density,
            )
        }
    }
}

@DsAccentsPreview
@Composable
private fun Preview() {
    Column(verticalArrangement = Arrangement.spacedBy(DsTheme.space.space16)) {
        DsDensity.entries.forEach { density ->
            DsSlashMenu(
                items = persistentListOf(
                    DsSlashItem(icon = Lucide.Folder, command = "/repo", value = "Otto · app"),
                    DsSlashItem(icon = Lucide.Sparkles, command = "/model", value = "Opus"),
                    DsSlashItem(icon = Lucide.GitBranch, command = "/branch", value = "agent/3"),
                    DsSlashItem(icon = Lucide.User, command = "/account", value = "Personal"),
                ),
                selected = 0,
                description = "Options",
                onSelect = {},
                density = density,
            )
        }
    }
}
