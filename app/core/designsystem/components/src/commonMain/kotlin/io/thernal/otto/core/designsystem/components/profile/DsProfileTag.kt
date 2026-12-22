package io.thernal.otto.core.designsystem.components.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/**
 * The profile's icon and its word, [label] ("Work"), in a tile tinted by the profile's hue: for a head's kind line, a
 * manager chat's row and a task's details, where there is room and a word helps. The label is its own spoken name.
 */
@Composable
fun DsProfileTag(
    profile: DsProfile,
    label: String,
    modifier: Modifier = Modifier,
) {
    DsProfileChip(profile = profile, label = label, modifier = modifier)
}

@DsPreview
@Composable
private fun Preview() {
    Row(horizontalArrangement = Arrangement.spacedBy(DsTheme.space.space8)) {
        DsProfileTag(profile = DsProfile.Personal, label = "Personal")
        DsProfileTag(profile = DsProfile.Work, label = "Work")
    }
}
