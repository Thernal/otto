package io.thernal.otto.features.sessions.impl.presentation.view.newagent.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import com.composables.icons.lucide.Cpu
import com.composables.icons.lucide.Folder
import com.composables.icons.lucide.GitBranch
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.TriangleAlert
import io.thernal.otto.core.designsystem.components.button.DsButton
import io.thernal.otto.core.designsystem.components.button.DsButtonEmphasis
import io.thernal.otto.core.designsystem.components.button.DsButtonSize
import io.thernal.otto.core.designsystem.components.button.emphasis.secondary
import io.thernal.otto.core.designsystem.components.button.size.small
import io.thernal.otto.core.designsystem.components.say.DsSay
import io.thernal.otto.core.designsystem.components.say.DsSayCallbacks
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.presentation.api.string.resolve
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.model.NewAgentNews
import org.jetbrains.compose.resources.stringResource
import otto.features.sessions.impl.generated.resources.Res
import otto.features.sessions.impl.generated.resources.new_agent_clone_from
import otto.features.sessions.impl.generated.resources.new_agent_cloning
import otto.features.sessions.impl.generated.resources.new_agent_cloning_text
import otto.features.sessions.impl.generated.resources.new_agent_no_computer
import otto.features.sessions.impl.generated.resources.new_agent_no_remote
import otto.features.sessions.impl.generated.resources.new_agent_not_cloned
import otto.features.sessions.impl.generated.resources.new_agent_offline
import otto.features.sessions.impl.generated.resources.new_agent_over
import otto.features.sessions.impl.generated.resources.new_agent_over_text
import otto.features.sessions.impl.generated.resources.new_agent_project
import otto.features.sessions.impl.generated.resources.new_agent_reading
import otto.features.sessions.impl.generated.resources.new_agent_retry
import otto.features.sessions.impl.generated.resources.new_agent_unread

@Composable
internal fun NewAgentSay(
    news: NewAgentNews,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var isOpen by rememberSaveable(news) { mutableStateOf(true) }
    val description = news.toDescription()

    DsSay(
        title = news.toTitle(),
        isOpen = isOpen,
        callbacks = DsSayCallbacks(onToggle = { isOpen = !isOpen }),
        modifier = modifier,
        icon = news.toIcon(),
        keys = if (news is NewAgentNews.Unread) {
            {
                DsButton(onClick = onRetry, emphasis = DsButtonEmphasis.secondary, size = DsButtonSize.small) {
                    DsText(text = stringResource(Res.string.new_agent_retry))
                }
            }
        } else {
            null
        },
        description = if (description == null) {
            null
        } else {
            { DsText(text = description) }
        },
    )
}

@Composable
private fun NewAgentNews.toTitle(): String {
    return when (this) {
        NewAgentNews.NoComputer -> stringResource(Res.string.new_agent_no_computer)
        is NewAgentNews.Offline -> stringResource(Res.string.new_agent_offline, computer)
        NewAgentNews.Reading -> stringResource(Res.string.new_agent_reading)
        is NewAgentNews.Unread -> stringResource(Res.string.new_agent_unread)
        is NewAgentNews.NotCloned -> stringResource(Res.string.new_agent_not_cloned)
        is NewAgentNews.NewProject -> stringResource(Res.string.new_agent_project)
        is NewAgentNews.Cloning -> stringResource(Res.string.new_agent_cloning, folder)
        is NewAgentNews.OverBudget -> stringResource(Res.string.new_agent_over, used, budget)
    }
}

@Composable
private fun NewAgentNews.toDescription(): String? {
    return when (this) {
        NewAgentNews.NoComputer, NewAgentNews.Reading, is NewAgentNews.Offline -> null

        is NewAgentNews.Unread -> reason.resolve()

        is NewAgentNews.NotCloned -> if (remote == null) {
            stringResource(Res.string.new_agent_no_remote, path)
        } else {
            stringResource(Res.string.new_agent_clone_from, remote, path)
        }

        is NewAgentNews.NewProject -> path

        is NewAgentNews.Cloning -> stringResource(Res.string.new_agent_cloning_text)

        is NewAgentNews.OverBudget -> stringResource(Res.string.new_agent_over_text)
    }
}

private fun NewAgentNews.toIcon(): ImageVector {
    return when (this) {
        is NewAgentNews.NotCloned, is NewAgentNews.Cloning -> Lucide.GitBranch
        is NewAgentNews.OverBudget -> Lucide.Cpu
        NewAgentNews.NoComputer, is NewAgentNews.Offline, is NewAgentNews.Unread -> Lucide.TriangleAlert
        NewAgentNews.Reading, is NewAgentNews.NewProject -> Lucide.Folder
    }
}

@DsPreview
@Composable
private fun Preview() {
    NewAgentSay(
        news = NewAgentNews.NotCloned(remote = "github.com/Thernal/recipes", path = "~/Desktop/Projects/Recipes"),
        onRetry = {},
    )
}
