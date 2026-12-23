package io.thernal.otto.features.otto.impl.presentation.view.otto.file.contract

import io.thernal.otto.features.otto.impl.presentation.view.otto.file.model.OttoFileItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.file.model.OttoFilePhase
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.persistentSetOf

/**
 * The [files] agents handed the owner, the newest first; which are [saved] on this phone, and where each one being
 * opened — or that did not open — is.
 */
data class OttoFilesState(
    val isLoaded: Boolean = false,
    val files: ImmutableList<OttoFileItem> = persistentListOf(),
    val saved: ImmutableSet<String> = persistentSetOf(),
    val progress: ImmutableMap<String, OttoFilePhase> = persistentMapOf(),
) {
    fun phaseOf(fileId: String): OttoFilePhase {
        return progress[fileId] ?: if (fileId in saved) {
            OttoFilePhase.Saved
        } else {
            OttoFilePhase.OnMac
        }
    }
}
