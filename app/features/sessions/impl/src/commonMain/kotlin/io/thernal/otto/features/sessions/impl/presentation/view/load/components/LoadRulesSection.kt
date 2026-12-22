package io.thernal.otto.features.sessions.impl.presentation.view.load.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import otto.features.sessions.impl.generated.resources.Res
import otto.features.sessions.impl.generated.resources.load_over_title
import otto.features.sessions.impl.generated.resources.load_rule_five_hours
import otto.features.sessions.impl.generated.resources.load_rule_memory
import otto.features.sessions.impl.generated.resources.load_rule_today
import otto.features.sessions.impl.generated.resources.load_rule_today_spent
import otto.features.sessions.impl.generated.resources.load_rule_wait
import otto.features.sessions.impl.generated.resources.load_rule_week
import otto.features.sessions.impl.generated.resources.load_rule_yours
import io.thernal.otto.core.designsystem.components.loadrules.DsLoadRules
import kotlinx.collections.immutable.persistentListOf
import org.jetbrains.compose.resources.stringResource

/** What Otto does over budget and at each gate. */
@Composable
internal fun LoadRulesSection(modifier: Modifier = Modifier) {
    DsLoadRules(
        title = stringResource(Res.string.load_over_title),
        rules = persistentListOf(
            stringResource(Res.string.load_rule_wait),
            stringResource(Res.string.load_rule_yours),
            stringResource(Res.string.load_rule_five_hours),
            stringResource(Res.string.load_rule_week),
            stringResource(Res.string.load_rule_today),
            stringResource(Res.string.load_rule_today_spent),
            stringResource(Res.string.load_rule_memory),
        ),
        modifier = modifier,
    )
}
