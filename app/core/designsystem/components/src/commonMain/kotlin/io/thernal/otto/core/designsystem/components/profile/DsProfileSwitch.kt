package io.thernal.otto.core.designsystem.components.profile

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import io.thernal.otto.core.designsystem.components.modifier.pressable
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/**
 * The tag as a key: the current profile, edged in its hue's accent so it reads as pressable, and a tap opens the other
 * profile's chat. It is drawn as tall as a tag, so it sits in a line of text without pushing it apart; its hit area is
 * the platform's 48 dp minimum touch target around it. [description] is what a screen reader says ("Work profile. Open the Personal chat").
 */
@Composable
fun DsProfileSwitch(
    profile: DsProfile,
    label: String,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactions = remember { MutableInteractionSource() }

    Box(
        modifier = modifier
            .clip(DsTheme.rounding.radiusXs)
            .pressable(onPress = onClick, interactionSource = interactions, role = Role.Button)
            .clearAndSetSemantics {
                role = Role.Button
                contentDescription = description
            },
        contentAlignment = Alignment.Center,
    ) {
        DsProfileChip(profile = profile, label = label, isEdged = true)
    }
}

@DsPreview
@Composable
private fun Preview() {
    Row(horizontalArrangement = Arrangement.spacedBy(DsTheme.space.space8)) {
        DsProfileSwitch(
            profile = DsProfile.Personal,
            label = "Personal",
            description = "Personal profile. Open the Work chat",
            onClick = {},
        )
        DsProfileSwitch(
            profile = DsProfile.Work,
            label = "Work",
            description = "Work profile. Open the Personal chat",
            onClick = {},
        )
    }
}
