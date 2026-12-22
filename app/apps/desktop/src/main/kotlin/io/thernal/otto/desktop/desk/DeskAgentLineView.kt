package io.thernal.otto.desktop.desk

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import io.thernal.otto.core.designsystem.components.bubble.DsBubble
import io.thernal.otto.core.designsystem.components.density.DsDensity
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/** One line of an agent's chat: the owner's words with how they came, the agent's, or a tool it ran. */
@Composable
internal fun DeskAgentLineView(line: DeskAgentLine) {
    when (line.kind) {
        DeskAgentLineKind.Owner -> Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(DsTheme.space.space2),
        ) {
            DsBubble(
                text = line.text,
                time = listOfNotNull(line.time, line.via).joinToString(" · "),
                isOwner = true,
                density = DsDensity.Desk,
            )
        }
        DeskAgentLineKind.Agent -> DsBubble(text = line.text, time = line.time, isMarkdown = true, density = DsDensity.Desk)
        DeskAgentLineKind.Step -> DsText(
            text = line.text,
            style = DsTheme.typography.caption,
            color = DsTheme.colors.content02,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
