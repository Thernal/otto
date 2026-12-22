package io.thernal.otto.features.sessions.impl.presentation.view.load.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import otto.features.sessions.impl.generated.resources.Res
import otto.features.sessions.impl.generated.resources.load_description
import otto.features.sessions.impl.generated.resources.load_heavy
import otto.features.sessions.impl.generated.resources.load_light
import otto.features.sessions.impl.generated.resources.load_none
import otto.features.sessions.impl.generated.resources.load_normal
import otto.features.sessions.impl.generated.resources.load_of
import otto.features.sessions.impl.generated.resources.load_over_held
import otto.features.sessions.impl.generated.resources.load_over_text
import otto.features.sessions.impl.generated.resources.load_over_title
import otto.features.sessions.impl.generated.resources.load_status_budget
import otto.features.sessions.impl.generated.resources.load_status_over
import io.thernal.otto.core.designsystem.components.loadbanner.DsLoadBanner
import io.thernal.otto.core.designsystem.components.loadbudget.DsLoadBudget
import io.thernal.otto.core.designsystem.components.loadbudget.DsLoadLegend
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import io.thernal.otto.features.sessions.impl.presentation.view.load.model.LoadBudget
import org.jetbrains.compose.resources.stringResource

/** The budget drawn, under a warning while it is passed; one line while no computer says its budget. */
@Composable
internal fun LoadBudgetSection(
    budget: LoadBudget?,
    held: Int,
    modifier: Modifier = Modifier,
) {
    if (budget == null) {
        DsText(
            text = stringResource(Res.string.load_none),
            modifier = modifier,
            style = DsTheme.typography.label,
            color = DsTheme.colors.content02,
        )
        return
    }
    val isOver = budget.used > budget.budget

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(DsTheme.space.space12)) {
        if (isOver) {
            DsLoadBanner(
                title = stringResource(Res.string.load_over_title),
                text = if (held == 0) {
                    stringResource(Res.string.load_over_text)
                } else {
                    stringResource(Res.string.load_over_held, held)
                },
            )
        }
        DsLoadBudget(
            used = budget.used,
            budget = budget.budget,
            ofBudget = stringResource(Res.string.load_of, budget.budget),
            status = if (isOver) {
                stringResource(Res.string.load_status_over)
            } else {
                stringResource(Res.string.load_status_budget)
            },
            segments = budget.segments,
            legend = DsLoadLegend(
                light = stringResource(Res.string.load_light),
                normal = stringResource(Res.string.load_normal),
                heavy = stringResource(Res.string.load_heavy),
            ),
            contentDescription = stringResource(Res.string.load_description, budget.used, budget.budget),
        )
    }
}
