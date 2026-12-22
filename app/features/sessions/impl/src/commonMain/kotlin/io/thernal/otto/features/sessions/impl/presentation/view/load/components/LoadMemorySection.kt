package io.thernal.otto.features.sessions.impl.presentation.view.load.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import otto.features.sessions.impl.generated.resources.Res
import otto.features.sessions.impl.generated.resources.load_gigabytes
import otto.features.sessions.impl.generated.resources.load_in_use
import otto.features.sessions.impl.generated.resources.load_memory
import otto.features.sessions.impl.generated.resources.load_memory_of
import otto.features.sessions.impl.generated.resources.load_past
import otto.features.sessions.impl.generated.resources.load_slot
import com.composables.icons.lucide.Hammer
import com.composables.icons.lucide.Lucide
import io.thernal.otto.core.designsystem.components.icon.DsIcon
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.components.usagebar.DsUsageBar
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import io.thernal.otto.features.sessions.impl.presentation.view.load.model.LoadMemory
import org.jetbrains.compose.resources.stringResource

/** A computer's memory in use, and who holds its build slot. */
@Composable
internal fun LoadMemorySection(memory: LoadMemory) {
    val space = DsTheme.space
    val computer = memory.computer

    LoadSectionHead(
        title = if (computer == null) {
            stringResource(Res.string.load_memory)
        } else {
            stringResource(Res.string.load_memory_of, computer)
        },
    )
    Column(
        modifier = Modifier.padding(horizontal = space.gutter),
        verticalArrangement = Arrangement.spacedBy(space.space8),
    ) {
        val size = stringResource(Res.string.load_gigabytes, memory.usedGb, memory.totalGb)
        DsUsageBar(
            label = stringResource(Res.string.load_in_use),
            percent = memory.percent,
            mark = MEMORY_MARK,
            detail = if (memory.percent >= MEMORY_MARK) {
                "$size · ${stringResource(Res.string.load_past, MEMORY_MARK)}"
            } else {
                size
            },
        )
        memory.slot?.let { slot ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(space.space6),
            ) {
                DsIcon(
                    icon = Lucide.Hammer,
                    contentDescription = stringResource(Res.string.load_slot),
                    size = DsTheme.size.iconSm,
                    tint = DsTheme.colors.content02,
                )
                DsText(text = slot, style = DsTheme.typography.caption, color = DsTheme.colors.content02)
            }
        }
    }
}

/** Free memory under a quarter: Otto starts nothing heavy. */
private const val MEMORY_MARK = 75
