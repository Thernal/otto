package io.thernal.otto.features.otto.impl.presentation.view.otto.components

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.Lucide
import io.thernal.otto.core.designsystem.components.badge.DsBadge
import io.thernal.otto.core.designsystem.components.badge.DsBadgeTone
import io.thernal.otto.core.designsystem.components.icon.DsIcon
import io.thernal.otto.core.designsystem.components.modifier.pressable
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.ot.OtSpace
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview

/**
 * What the chat's head says at its end: [text], the computer or why Otto does not answer; nothing when it is empty and
 * there is nothing to choose. With [onChoose] it opens the managers ([chooseLabel] says so); [others] is how many chats
 * wait on the owner there ([othersDescription]).
 */
@Composable
internal fun OttoChatWhere(
    text: String,
    modifier: Modifier = Modifier,
    onChoose: (() -> Unit)? = null,
    chooseLabel: String? = null,
    others: Int = 0,
    othersDescription: String? = null,
) {
    if (text.isEmpty() && onChoose == null) {
        return
    }
    val press = if (onChoose != null) {
        Modifier
            .clip(RoundedCornerShape(OtTheme.metrics.radiusSm))
            .pressable(
                onPress = onChoose,
                interactionSource = remember { MutableInteractionSource() },
                role = Role.Button,
                label = chooseLabel,
            )
    } else {
        Modifier
    }

    Row(
        modifier = modifier
            .then(press)
            .heightIn(min = OtTheme.metrics.targetMin)
            .padding(horizontal = OtSpace.s8),
        horizontalArrangement = Arrangement.spacedBy(OtSpace.s4),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DsText(
            text = text,
            modifier = Modifier.weight(weight = 1f, fill = false),
            style = OtTheme.type.small,
            color = OtTheme.colors.content05,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (others > 0) {
            DsBadge(count = others, contentDescription = othersDescription, tone = DsBadgeTone.Attention)
        }
        if (onChoose != null) {
            DsIcon(
                icon = Lucide.ChevronDown,
                contentDescription = null,
                size = OtTheme.metrics.iconLg,
                tint = OtTheme.colors.content05,
            )
        }
    }
}

@DsPreview
@Composable
private fun Preview() {
    OttoChatWhere(text = "Quiet Heron", onChoose = {}, others = 1)
}
