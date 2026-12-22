package io.thernal.otto.core.designsystem.components.agreement

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/**
 * One agreement between managers on Load: what is agreed ([label], "Phone tests run on") and, at the end, [choice] —
 * a [DsAgreementKey] in the caller's menu.
 */
@Composable
fun DsAgreementRow(
    label: String,
    modifier: Modifier = Modifier,
    choice: @Composable () -> Unit,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(DsTheme.space.space12),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DsText(text = label, modifier = Modifier.weight(1f), style = DsTheme.typography.body, maxLines = 2)
        choice()
    }
}

@DsPreview
@Composable
private fun Preview() {
    DsAgreementRow(label = "Heavy builds run on") {
        DsAgreementKey(value = "The repo's own", description = "Heavy builds run on the repo's own", onClick = {})
    }
}
