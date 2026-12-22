package io.thernal.otto.features.sessions.impl.presentation.view.load.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import io.thernal.otto.features.sessions.impl.presentation.view.load.contract.LoadState

/**
 * In the design's order: what the managers agreed, the budget, who holds it, what is held back, accounts, memory and
 * rules.
 */
@Composable
internal fun LoadBody(
    state: State<LoadState>,
    modifier: Modifier = Modifier,
    onAgree: (topic: String, on: String) -> Unit = { _, _ -> },
) {
    val load = state.value
    if (!load.isLoaded) {
        return
    }
    val space = DsTheme.space
    val inset = Modifier.padding(horizontal = space.gutter, vertical = space.space8)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(bottom = space.space24),
    ) {
        LoadAgreements(
            agreements = load.agreements,
            choices = load.agreeChoices,
            problem = load.agreeProblem,
            onAgree = onAgree,
        )
        LoadBudgetSection(budget = load.budget, held = load.queue.size, modifier = inset)
        if (load.budget != null) {
            LoadHolders(holders = load.holders, idle = load.idle)
        }
        LoadQueue(queue = load.queue)
        LoadAccounts(accounts = load.accounts)
        load.memories.forEach { memory -> LoadMemorySection(memory = memory) }
        LoadRulesSection(modifier = inset)
    }
}
