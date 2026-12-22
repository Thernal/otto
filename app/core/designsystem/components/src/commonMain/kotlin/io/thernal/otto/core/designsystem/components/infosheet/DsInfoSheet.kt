package io.thernal.otto.core.designsystem.components.infosheet

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Sparkles
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsAccentsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/**
 * Material's bottom sheet with an agent's info: its [title], its [rows] and a row of [keys] at the foot. It opens
 * whole, and what does not fit scrolls.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DsInfoSheet(
    title: String,
    rows: ImmutableList<DsInfoRow>,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    keys: (@Composable RowScope.() -> Unit)? = null,
) {
    val space = DsTheme.space

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = modifier,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = DsTheme.rounding.radiusSheet,
        containerColor = DsTheme.colors.background05,
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = space.gutter)
                .padding(bottom = space.space16),
            verticalArrangement = Arrangement.spacedBy(space.space12),
        ) {
            DsText(
                text = title,
                modifier = Modifier.semantics { heading() },
                style = DsTheme.typography.heading,
            )
            DsInfoList(rows = rows)
            if (keys != null) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(space.space8),
                    content = keys,
                )
            }
        }
    }
}

@DsAccentsPreview
@Composable
private fun Preview() {
    DsInfoSheet(
        title = "Notification taps",
        rows = persistentListOf(DsInfoRow(icon = Lucide.Sparkles, label = "Model", value = "Opus")),
        onDismiss = {},
    )
}
