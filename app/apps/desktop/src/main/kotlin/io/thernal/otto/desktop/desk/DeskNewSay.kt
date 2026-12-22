package io.thernal.otto.desktop.desk

import io.thernal.otto.core.designsystem.components.density.DsDensity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.composables.icons.lucide.Cpu
import com.composables.icons.lucide.Folder
import com.composables.icons.lucide.GitBranch
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.TriangleAlert
import io.thernal.otto.core.designsystem.components.button.DsButton
import io.thernal.otto.core.designsystem.components.button.DsButtonEmphasis
import io.thernal.otto.core.designsystem.components.button.DsButtonSize
import io.thernal.otto.core.designsystem.components.button.size.small
import io.thernal.otto.core.designsystem.components.button.emphasis.secondary
import io.thernal.otto.core.designsystem.components.say.DsSay
import io.thernal.otto.core.designsystem.components.say.DsSayCallbacks
import io.thernal.otto.core.designsystem.components.text.DsText

/** One word on a new agent's start, open as it arrives; a list that was not read offers to be read again. */
@Composable
internal fun DeskNewSay(
    news: DeskNewNews,
    onRetry: () -> Unit,
) {
    var isOpen by remember(news) { mutableStateOf(true) }
    val text = news.text
    DsSay(
        title = news.title,
        isOpen = isOpen,
        callbacks = DsSayCallbacks(onToggle = { isOpen = !isOpen }),
        icon = when (news.kind) {
            DeskNewNewsKind.Problem, DeskNewNewsKind.Unread -> Lucide.TriangleAlert
            DeskNewNewsKind.Reading -> Lucide.Folder
            DeskNewNewsKind.Clone -> Lucide.GitBranch
            DeskNewNewsKind.Load -> Lucide.Cpu
        },
        density = DsDensity.Desk,
        keys = if (news.kind == DeskNewNewsKind.Unread) {
            {
                DsButton(onClick = onRetry, emphasis = DsButtonEmphasis.secondary, size = DsButtonSize.small) {
                    DsText(text = "Try again")
                }
            }
        } else {
            null
        },
        description = if (text == null) {
            null
        } else {
            { DsText(text = text) }
        },
    )
}
