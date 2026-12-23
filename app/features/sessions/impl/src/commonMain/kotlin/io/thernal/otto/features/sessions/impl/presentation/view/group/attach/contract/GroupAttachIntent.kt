package io.thernal.otto.features.sessions.impl.presentation.view.group.attach.contract

import io.thernal.otto.features.otto.api.domain.model.OttoSharedFile
import io.thernal.otto.features.otto.api.domain.model.OttoSharedPhoto

/** Something chosen for the terminal of the session [sessionId]. */
sealed interface GroupAttachIntent {
    val sessionId: String

    data class Photo(
        override val sessionId: String,
        val photo: OttoSharedPhoto,
    ) : GroupAttachIntent

    data class File(
        override val sessionId: String,
        val file: OttoSharedFile,
    ) : GroupAttachIntent
}
