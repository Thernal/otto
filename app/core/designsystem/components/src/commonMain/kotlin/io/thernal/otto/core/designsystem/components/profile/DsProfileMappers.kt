package io.thernal.otto.core.designsystem.components.profile

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import com.composables.icons.lucide.Briefcase
import com.composables.icons.lucide.House
import com.composables.icons.lucide.Lucide
import io.thernal.otto.core.designsystem.foundation.color.DsHue
import io.thernal.otto.core.designsystem.foundation.color.profilePersonal
import io.thernal.otto.core.designsystem.foundation.color.profileWork
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/** The profile's Lucide icon: a house for Personal, a briefcase for Work. */
fun DsProfile.icon(): ImageVector {
    return when (this) {
        DsProfile.Personal -> Lucide.House
        DsProfile.Work -> Lucide.Briefcase
    }
}

/** The profile's fixed hue pair, from the task palette. */
@Composable
fun DsProfile.hue(): DsHue {
    return when (this) {
        DsProfile.Personal -> DsTheme.colors.profilePersonal
        DsProfile.Work -> DsTheme.colors.profileWork
    }
}
