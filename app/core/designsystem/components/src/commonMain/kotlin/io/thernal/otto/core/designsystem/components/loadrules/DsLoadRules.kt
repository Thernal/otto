package io.thernal.otto.core.designsystem.components.loadrules

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/** The fixed rules of the load, outlined: a [title] over one line each. */
@Composable
fun DsLoadRules(
    title: String,
    rules: ImmutableList<String>,
    modifier: Modifier = Modifier,
) {
    val typography = DsTheme.typography
    val space = DsTheme.space

    Column(
        modifier = modifier
            .fillMaxWidth()
            .border(
                width = DsTheme.borderWidth.hairline,
                color = DsTheme.colors.border01,
                shape = DsTheme.rounding.radiusMd,
            )
            .padding(space.space16),
        verticalArrangement = Arrangement.spacedBy(space.space8),
    ) {
        DsText(
            text = title,
            modifier = Modifier.semantics { heading() },
            style = typography.label.copy(fontWeight = typography.weights.medium),
        )
        rules.forEach { rule -> DsText(text = rule, style = typography.label, color = DsTheme.colors.content02) }
    }
}

@DsPreview
@Composable
private fun Preview() {
    DsLoadRules(title = "Over budget", rules = persistentListOf("Otto's own starts wait", "Yours always run"))
}
