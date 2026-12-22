package io.thernal.otto.core.designsystem.components.chiprow

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.composables.icons.lucide.Folder
import com.composables.icons.lucide.GitBranch
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.User
import io.thernal.otto.core.designsystem.components.density.DsDensity
import io.thernal.otto.core.designsystem.components.icon.DsIcon
import io.thernal.otto.core.designsystem.components.modelmark.DsModelMark
import io.thernal.otto.core.designsystem.foundation.theme.DsAccentsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/** A new agent's options as [DsChipKey]s above the input, in one line that scrolls sideways. */
@Composable
fun DsChipRow(
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = DsTheme.space.gutter, vertical = DsTheme.space.space4),
        horizontalArrangement = Arrangement.spacedBy(DsTheme.space.space8),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

@DsAccentsPreview
@Composable
private fun Preview() {
    Column {
        DsDensity.entries.forEach { density ->
            DsChipRow {
                DsChipKey(label = "Otto · app", description = "Repo", onClick = {}, density = density) {
                    DsIcon(icon = Lucide.Folder, contentDescription = null, size = DsTheme.size.iconSm)
                }
                DsChipKey(label = "Opus", description = "Model", onClick = {}, density = density) {
                    DsModelMark(letter = "O", description = "Opus")
                }
                DsChipKey(label = "agent/3", description = "Branch", onClick = {}, density = density) {
                    DsIcon(icon = Lucide.GitBranch, contentDescription = null, size = DsTheme.size.iconSm)
                }
                DsChipKey(label = "Personal", description = "Account", onClick = {}, density = density) {
                    DsIcon(icon = Lucide.User, contentDescription = null, size = DsTheme.size.iconSm)
                }
            }
        }
    }
}
