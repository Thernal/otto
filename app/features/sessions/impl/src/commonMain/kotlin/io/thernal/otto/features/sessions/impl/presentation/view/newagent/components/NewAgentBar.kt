package io.thernal.otto.features.sessions.impl.presentation.view.newagent.components

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import otto.features.sessions.impl.generated.resources.Res
import otto.features.sessions.impl.generated.resources.new_agent_title
import otto.features.sessions.impl.generated.resources.sessions_back
import com.composables.icons.lucide.ArrowLeft
import com.composables.icons.lucide.Lucide
import io.thernal.otto.core.designsystem.components.appbar.DsAppBar
import io.thernal.otto.core.designsystem.components.button.DsButtonEmphasis
import io.thernal.otto.core.designsystem.components.button.DsButtonSize
import io.thernal.otto.core.designsystem.components.button.DsIconButton
import io.thernal.otto.core.designsystem.components.button.emphasis.quiet
import io.thernal.otto.core.designsystem.components.button.size.small
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import io.thernal.otto.features.sessions.impl.domain.model.AgentStartModel
import org.jetbrains.compose.resources.stringResource

/** [folder] and [model] under "New agent": where it will work. */
internal data class NewAgentBarState(
    val folder: String?,
    val model: AgentStartModel,
)

@Composable
internal fun NewAgentBar(
    state: State<NewAgentBarState>,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bar = state.value

    DsAppBar(
        modifier = modifier,
        navigation = {
            DsIconButton(
                icon = Lucide.ArrowLeft,
                contentDescription = stringResource(Res.string.sessions_back),
                onClick = onBack,
                emphasis = DsButtonEmphasis.quiet,
                size = DsButtonSize.small,
            )
        },
    ) {
        Column(modifier = Modifier.weight(1f)) {
            DsText(
                text = stringResource(Res.string.new_agent_title),
                style = DsTheme.typography.heading,
                maxLines = 1,
            )
            DsText(
                text = listOfNotNull(bar.folder, bar.model.name).joinToString(separator = " · "),
                style = DsTheme.typography.caption,
                color = DsTheme.colors.content02,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
