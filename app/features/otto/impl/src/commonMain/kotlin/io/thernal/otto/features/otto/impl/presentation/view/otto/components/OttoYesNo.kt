package io.thernal.otto.features.otto.impl.presentation.view.otto.components

import otto.features.otto.impl.generated.resources.Res
import otto.features.otto.impl.generated.resources.otto_no
import otto.features.otto.impl.generated.resources.otto_yes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.thernal.otto.core.designsystem.components.button.DsButton
import io.thernal.otto.core.designsystem.components.button.DsButtonEmphasis
import io.thernal.otto.core.designsystem.components.button.emphasis.secondary
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import org.jetbrains.compose.resources.stringResource

/**
 * The two answers to a yes-or-no question of Otto's, side by side and as wide as each other — the going-on one at the
 * end, where every answer of the app's sits (Deny, then Allow); [onAnswer] takes the answer's words, sent as the
 * owner's message.
 */
@Composable
internal fun OttoYesNo(
    onAnswer: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val yes = stringResource(Res.string.otto_yes)
    val no = stringResource(Res.string.otto_no)

    Row(modifier = modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DsTheme.space.space8)) {
        DsButton(onClick = { onAnswer(no) }, modifier = Modifier.weight(1f), emphasis = DsButtonEmphasis.secondary) {
            DsText(text = no)
        }
        DsButton(onClick = { onAnswer(yes) }, modifier = Modifier.weight(1f)) {
            DsText(text = yes)
        }
    }
}

@DsPreview
@Composable
private fun Preview() {
    OttoYesNo(onAnswer = {})
}
