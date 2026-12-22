package io.thernal.otto.core.designsystem.components.repofolder

import androidx.compose.runtime.Immutable

/** [onNew] adds the New agent key a pointer's row has; [onLongPress] is the folder's long press (its name, to change). */
@Immutable
data class DsRepoFolderCallbacks(
    val onToggle: () -> Unit,
    val onNew: (() -> Unit)? = null,
    val onLongPress: (() -> Unit)? = null,
)
