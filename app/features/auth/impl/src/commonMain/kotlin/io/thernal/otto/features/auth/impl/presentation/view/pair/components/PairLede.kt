package io.thernal.otto.features.auth.impl.presentation.view.pair.components

import otto.features.auth.impl.generated.resources.Res
import otto.features.auth.impl.generated.resources.auth_pair_command
import otto.features.auth.impl.generated.resources.auth_pair_lede
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import org.jetbrains.compose.resources.stringResource

/** What to run on the Mac, the command set in mono inside the sentence. */
@Composable
internal fun PairLede(modifier: Modifier = Modifier) {
    // Unformatted on purpose: the placeholder marks where the command goes, in its own style.
    val sentence = stringResource(Res.string.auth_pair_lede)
    val command = stringResource(Res.string.auth_pair_command)
    val codeStyle = DsTheme.typography.codeInline

    DsText(
        text = buildAnnotatedString {
            val parts = sentence.split(COMMAND_PLACEHOLDER, limit = 2)
            append(parts.first())
            withStyle(codeStyle) { append(command) }
            parts.getOrNull(1)?.let(::append)
        },
        modifier = modifier,
        color = DsTheme.colors.content02,
    )
}

private const val COMMAND_PLACEHOLDER = "%1\$s"

@DsPreview
@Composable
private fun Preview() {
    PairLede()
}
