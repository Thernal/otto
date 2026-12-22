package io.thernal.otto.features.sessions.impl.presentation.view.load.components

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.thernal.otto.core.designsystem.components.sectionheader.DsSectionHeader
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

@Composable
internal fun LoadSectionHead(
    title: String,
    count: Int? = null,
) {
    DsSectionHeader(
        title = title,
        modifier = Modifier.padding(horizontal = DsTheme.space.gutter),
        meta = count?.toString(),
    )
}
