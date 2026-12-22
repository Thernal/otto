package io.thernal.otto.desktop.desk

import io.thernal.otto.desktop.Outcome
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/**
 * The load view: what the managers agreed, then one computer's budget, its holders and what is held back, beside the
 * accounts, the memory and the rules.
 */
@Composable
internal fun DeskLoadPane(
    load: DeskLoad,
    agreements: DeskAgreements,
    onAgree: suspend (topic: String, on: String) -> Outcome,
    modifier: Modifier = Modifier,
) {
    val space = DsTheme.space

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isWide = maxWidth >= TWO_COLUMNS
        val scrolled = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = space.space24, end = space.space24, top = space.space16, bottom = space.space24)
        if (isWide) {
            Row(modifier = scrolled, horizontalArrangement = Arrangement.spacedBy(space.space32)) {
                LoadColumn(Modifier.weight(1f)) {
                    DeskLoadAgreements(agreements, onAgree)
                    DeskLoadBudget(load)
                }
                LoadColumn(Modifier.weight(1f)) { DeskLoadLimits(load) }
            }
        } else {
            LoadColumn(scrolled) {
                DeskLoadAgreements(agreements, onAgree)
                DeskLoadBudget(load)
                DeskLoadLimits(load)
            }
        }
    }
}

@Composable
private fun LoadColumn(
    modifier: Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(DsTheme.space.space12),
        content = content,
    )
}

/** Under this the two columns are too narrow for their names. */
private val TWO_COLUMNS = 640.dp
