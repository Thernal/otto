package io.thernal.otto.features.otto.impl.presentation.view.otto.components

import otto.features.otto.impl.generated.resources.Res
import otto.features.otto.impl.generated.resources.otto_action_no_output
import otto.features.otto.impl.generated.resources.otto_action_output
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import org.jetbrains.compose.resources.stringResource

/** What the program wrote, last lines of stdout and stderr, in mono and folded until asked for. */
@Composable
internal fun OttoActionOutput(
    output: String?,
    modifier: Modifier = Modifier,
) {
    if (output.isNullOrBlank()) {
        DsText(
            text = stringResource(Res.string.otto_action_no_output),
            modifier = modifier,
            style = DsTheme.typography.caption,
            color = DsTheme.colors.content03,
        )
        return
    }
    OttoActionCollapsible(title = stringResource(Res.string.otto_action_output), modifier = modifier) {
        DsText(
            text = output,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = OutputMaxHeight)
                .background(color = DsTheme.colors.background03, shape = DsTheme.rounding.radiusXs)
                .verticalScroll(rememberScrollState())
                .padding(DsTheme.space.space8),
            style = DsTheme.typography.code,
        )
    }
}

private val OutputMaxHeight = 240.dp

@DsPreview
@Composable
private fun Preview() {
    OttoActionOutput(output = "/dev/disk3s1s1  926Gi  868Gi   58Gi    94%    /\n")
}
