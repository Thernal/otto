package io.thernal.otto.desktop.desk

import androidx.compose.ui.graphics.vector.ImageVector

/** One row of a Settings section; with [onClick] the whole row is pressed. */
data class DeskSettingsRow(
    val icon: ImageVector,
    val title: String,
    val text: String,
    val end: String? = null,
    val onClick: (() -> Unit)? = null,
)
