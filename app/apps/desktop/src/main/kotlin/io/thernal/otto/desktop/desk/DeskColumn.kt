package io.thernal.otto.desktop.desk

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.onPreviewKeyEvent
import com.composables.icons.lucide.History
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Settings
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import io.thernal.otto.desktop.layout.DeskLayout

/**
 * The column, in the phone's order: Otto first, what needs the owner (or the computers that are not reachable), the
 * agents by repo under the computers' tabs and the selected one's line (its Otto key and its load), then the Archive and
 * Settings at its foot. While it holds the focus, a ring marks the
 * cursor and the arrows move it.
 */
@Composable
internal fun DeskColumn(
    desk: DeskState,
    page: DeskPage,
    layout: DeskLayout,
    ui: DeskUi,
    navigator: DeskNavigator,
    modifier: Modifier = Modifier,
) {
    val colors = DsTheme.colors
    val agents = desk.agents
    val focus = remember { FocusRequester() }
    var isFocused by remember { mutableStateOf(false) }
    LaunchedEffect(ui.columnRequests) {
        if (ui.columnRequests > 0) {
            focus.requestFocus()
        }
    }
    val rows = columnRows(agents, layout.folded, navigator.tab)
    val listed = rows.filter { it is DeskColumnRow.Folder || it is DeskColumnRow.Agent }
    val cursor = navigator.cursor?.key.takeIf { isFocused }
    val list = rememberLazyListState()
    LaunchedEffect(cursor) {
        val index = listed.indexOfFirst { it.key == cursor }
        val isShown = list.layoutInfo.visibleItemsInfo.any { it.index == index }
        if (index >= 0 && !isShown) {
            list.scrollToItem(index)
        }
    }
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background05)
            .focusRequester(focus)
            .onFocusChanged { isFocused = it.hasFocus }
            .onPreviewKeyEvent { columnKey(it, navigator) }
            .focusable(),
    ) {
        DeskOttoRow(
            desk = desk,
            isSelected = page == DeskPage.Chat,
            onClick = navigator::openOtto,
            modifier = Modifier.deskCursor(cursor == DeskColumnRow.Otto.key),
        )
        if (agents.needs.isNotEmpty()) {
            DeskNeedRow(count = agents.needs.size, onClick = navigator::openNeed)
        }
        DeskAgentsHead(
            onNew = navigator::openOtto,
            hasFolders = rows.any { it is DeskColumnRow.Folder },
            isAnyOpen = navigator.isAnyFolderOpen,
            onToggleAll = navigator::toggleAllFolders,
        )
        DeskComputerBar(agents = agents, navigator = navigator)
        LazyColumn(
            state = list,
            modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = DsTheme.space.space8),
        ) {
            if (listed.isEmpty()) {
                item {
                    DsText(
                        text = "None open",
                        modifier = Modifier.padding(DsTheme.space.space12),
                        style = DsTheme.typography.label,
                        color = colors.content02,
                    )
                }
            }
            items(listed, key = { it.key }) { row ->
                DeskTreeRow(row = row, page = page, layout = layout, navigator = navigator, isCursor = cursor == row.key)
            }
        }
        DeskFootRow(
            icon = Lucide.History,
            label = "Archive",
            count = agents.closed.size.takeIf { it > 0 },
            chord = DeskChords.Archive,
            isSelected = page == DeskPage.Archive,
            onClick = { navigator.show(DeskPage.Archive) },
            modifier = Modifier.deskCursor(cursor == DeskColumnRow.Archive.key),
        )
        DeskFootRow(
            icon = Lucide.Settings,
            label = "Settings",
            count = null,
            chord = DeskChords.Settings,
            isSelected = page == DeskPage.Settings,
            onClick = { navigator.show(DeskPage.Settings) },
            modifier = Modifier.deskCursor(cursor == DeskColumnRow.Settings.key),
        )
    }
}
