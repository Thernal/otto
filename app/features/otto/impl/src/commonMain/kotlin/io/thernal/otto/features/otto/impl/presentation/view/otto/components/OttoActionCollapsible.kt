package io.thernal.otto.features.otto.impl.presentation.view.otto.components

import otto.features.otto.impl.generated.resources.Res
import otto.features.otto.impl.generated.resources.otto_action_collapse
import otto.features.otto.impl.generated.resources.otto_action_expand
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import io.thernal.otto.core.designsystem.components.button.DsButton
import io.thernal.otto.core.designsystem.components.button.DsButtonEmphasis
import io.thernal.otto.core.designsystem.components.button.DsButtonSize
import io.thernal.otto.core.designsystem.components.button.emphasis.quiet
import io.thernal.otto.core.designsystem.components.button.size.small
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import org.jetbrains.compose.resources.stringResource

/** A titled part that folds: what a card shows only when the owner asks — its output, what runs. */
@Composable
internal fun OttoActionCollapsible(
    title: String,
    modifier: Modifier = Modifier,
    isInitiallyExpanded: Boolean = false,
    content: @Composable () -> Unit,
) {
    var isExpanded by remember { mutableStateOf(isInitiallyExpanded) }
    val typography = DsTheme.typography

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(DsTheme.space.space4)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DsText(
                text = title,
                style = typography.caption.copy(fontWeight = typography.weights.heavy),
                color = DsTheme.colors.content02,
            )
            DsButton(
                onClick = { isExpanded = !isExpanded },
                emphasis = DsButtonEmphasis.quiet,
                size = DsButtonSize.small,
            ) {
                DsText(
                    text = stringResource(
                        if (isExpanded) {
                            Res.string.otto_action_collapse
                        } else {
                            Res.string.otto_action_expand
                        },
                    ),
                )
            }
        }
        if (isExpanded) {
            content()
        }
    }
}

@DsPreview
@Composable
private fun Preview() {
    OttoActionCollapsible(title = "Output", isInitiallyExpanded = true) {
        DsText(text = "tagged 2.4.0", style = DsTheme.typography.code)
    }
}
