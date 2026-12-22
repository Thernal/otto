package io.thernal.otto.core.designsystem.components.emptystate

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import com.composables.icons.lucide.CameraOff
import com.composables.icons.lucide.Lucide
import io.thernal.otto.core.designsystem.components.button.DsButton
import io.thernal.otto.core.designsystem.components.button.DsButtonEmphasis
import io.thernal.otto.core.designsystem.components.button.DsButtonSize
import io.thernal.otto.core.designsystem.components.button.emphasis.secondary
import io.thernal.otto.core.designsystem.components.button.size.small
import io.thernal.otto.core.designsystem.components.icon.DsIcon
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.components.tone.DsTone
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/** About 34 characters of body text. */
private val TextMaxWidth = DsTheme.space.space32 * 9

/**
 * What a place says when it has nothing, or cannot have anything now: a mark in a tonal circle, a title and a
 * line. [DsTone.Neutral] is calm, on the page itself; [DsTone.Bad] is a problem: the same, its mark in the
 * error colour — said plainly, not shouted. It spans the width it is given and centres itself in it.
 * [actions] are small buttons.
 */
@Composable
fun DsEmptyState(
    icon: ImageVector,
    title: String,
    text: String,
    modifier: Modifier = Modifier,
    tone: DsTone = DsTone.Neutral,
    actions: (@Composable RowScope.() -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val isProblem = tone == DsTone.Bad
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = DsTheme.space.space20, vertical = DsTheme.space.space32),
        verticalArrangement = Arrangement.spacedBy(DsTheme.space.space8),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .padding(bottom = DsTheme.space.space8)
                .size(DsTheme.size.control)
                .background(
                    color = if (isProblem) {
                        scheme.errorContainer
                    } else {
                        scheme.secondaryContainer
                    },
                    shape = CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            DsIcon(
                icon = icon,
                contentDescription = null,
                size = DsTheme.size.iconLg,
                tint = if (isProblem) {
                    scheme.onErrorContainer
                } else {
                    scheme.onSecondaryContainer
                },
            )
        }
        DsText(text = title, style = DsTheme.typography.title, textAlign = TextAlign.Center)
        DsText(
            text = text,
            modifier = Modifier.widthIn(max = TextMaxWidth),
            color = scheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        if (actions != null) {
            Spacer(modifier = Modifier.height(DsTheme.space.space8))
            Row(
                horizontalArrangement = Arrangement.spacedBy(
                    space = DsTheme.space.space12,
                    alignment = Alignment.CenterHorizontally,
                ),
                content = actions,
            )
        }
    }
}

@DsPreview
@Composable
private fun Preview() {
    Column(verticalArrangement = Arrangement.spacedBy(DsTheme.space.space16)) {
        DsEmptyState(
            icon = Lucide.CameraOff,
            title = "Camera is off",
            text = "Otto can't use the camera. Turn it on in Android's settings, or type the code instead.",
            tone = DsTone.Bad,
        ) {
            DsButton(onClick = {}, emphasis = DsButtonEmphasis.secondary, size = DsButtonSize.small) {
                DsText(text = "Open settings")
            }
        }
        DsEmptyState(
            modifier = Modifier.fillMaxWidth(),
            icon = Lucide.CameraOff,
            title = "All clear",
            text = "Nothing needs you.",
        )
    }
}
