package io.thernal.otto.features.otto.impl.presentation.view.otto.components

import io.thernal.otto.features.otto.impl.presentation.view.otto.action.model.OttoActionRunItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.action.preview.OttoActionRunItemPreviewProvider
import otto.features.otto.impl.generated.resources.Res
import otto.features.otto.impl.generated.resources.otto_action_arg_input
import otto.features.otto.impl.generated.resources.otto_action_folder
import otto.features.otto.impl.generated.resources.otto_action_script
import otto.features.otto.impl.generated.resources.otto_action_what_runs
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.unit.dp
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import org.jetbrains.compose.resources.stringResource

/**
 * Exactly what runs, as the owner signs it: the program, each argument on a line of its own — an input marked, with
 * the label of what fills it —, the folder, and for a script its sha-256 and its whole text.
 */
@Composable
internal fun OttoActionRunBlock(
    run: OttoActionRunItem,
    modifier: Modifier = Modifier,
) {
    val typography = DsTheme.typography
    val colors = DsTheme.colors
    val space = DsTheme.space

    OttoActionCollapsible(
        title = stringResource(Res.string.otto_action_what_runs),
        modifier = modifier,
        isInitiallyExpanded = true,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(color = colors.background03, shape = DsTheme.rounding.radiusXs)
                .padding(space.space8),
            verticalArrangement = Arrangement.spacedBy(space.space4),
        ) {
            DsText(text = run.program, style = typography.code.copy(fontWeight = typography.weights.heavy))
            run.args.forEach { arg ->
                if (arg.isInput) {
                    DsText(
                        text = stringResource(Res.string.otto_action_arg_input, arg.text),
                        modifier = Modifier.padding(start = space.space12),
                        style = typography.code,
                        color = colors.attention,
                    )
                } else {
                    DsText(text = arg.text, modifier = Modifier.padding(start = space.space12), style = typography.code)
                }
            }
            DsText(
                text = stringResource(Res.string.otto_action_folder) + FOLDER_SEPARATOR + run.cwd,
                style = typography.code,
                color = colors.content03,
            )
            if (run.script != null) {
                DsText(
                    text = stringResource(Res.string.otto_action_script, run.script.sha256),
                    style = typography.caption,
                    color = colors.content03,
                )
                DsText(
                    text = run.script.text,
                    modifier = Modifier
                        .heightIn(max = ScriptMaxHeight)
                        .verticalScroll(rememberScrollState()),
                    style = typography.code,
                )
            }
        }
    }
}

private val ScriptMaxHeight = 240.dp
private const val FOLDER_SEPARATOR = ": "

@DsPreview
@Composable
private fun Preview(@PreviewParameter(OttoActionRunItemPreviewProvider::class) run: OttoActionRunItem) {
    OttoActionRunBlock(run = run)
}
