package io.thernal.otto.desktop.desk

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.thernal.otto.core.designsystem.components.needbar.DsNeedBar

/** How many need you, as the phone's card above the agents: the count on an amber disc and Open; a press opens the oldest. */
@Composable
internal fun DeskNeedRow(
    count: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    DeskTip(text = "Open the oldest that needs you  ${DeskChords.Needs.label()}") {
        DsNeedBar(
            count = count,
            text = if (count == 1) "agent needs you" else "agents need you",
            openLabel = "Open",
            description = "Open the oldest that needs you",
            onOpen = onClick,
            modifier = modifier,
        )
    }
}
