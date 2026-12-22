package io.thernal.otto.desktop.desk

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import kotlinx.coroutines.launch

/**
 * The archive: the search and its rows, the open chat beside them. The first row's chat opens by itself; a narrow page
 * shows the rows or the chat pressed, one at a time.
 */
@Composable
internal fun DeskArchivePane(
    archive: DeskArchive,
    actions: DeskActions,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    var isReading by remember { mutableStateOf(false) }
    val border = DsTheme.colors.border01

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isWide = maxWidth >= SPLIT_FROM
        val rows = archive.rows
        val isSelectedListed = rows.any { it.key == archive.selected?.key }
        LaunchedEffect(isWide, rows.firstOrNull()?.key, isSelectedListed) {
            val first = rows.firstOrNull()
            if (isWide && !isSelectedListed && first != null) {
                actions.archive.onOpen(first)
            }
        }
        val onPress: (DeskClosed) -> Unit = { closed ->
            isReading = true
            scope.launch { actions.archive.onOpen(closed) }
        }
        val onReopen: (DeskClosed) -> Unit = { closed -> actions.onPage(closed.toReopenPage()) }
        if (isWide) {
            Row(modifier = Modifier.fillMaxSize()) {
                DeskArchiveResults(archive, actions.archive, onPress, Modifier.width(RESULTS_WIDTH).fillMaxHeight())
                DeskClosedPane(
                    archive = archive,
                    actions = actions.archive,
                    onReopen = onReopen,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .drawBehind {
                            val stroke = 1.dp.toPx()
                            drawLine(border, Offset(stroke / 2, 0f), Offset(stroke / 2, size.height), stroke)
                        },
                )
            }
        } else if (isReading && archive.selected != null) {
            DeskClosedPane(archive, actions.archive, onReopen, onBack = { isReading = false })
        } else {
            DeskArchiveResults(archive, actions.archive, onPress)
        }
    }
}

private val SPLIT_FROM = 640.dp
private val RESULTS_WIDTH = 320.dp
