package io.thernal.otto.features.otto.impl.presentation.view.otto.file.contract

import io.thernal.otto.features.otto.impl.presentation.view.otto.file.model.OttoFileItem

sealed interface OttoFilesIntent {
    /** The card was tapped: its copy on the phone is opened, or taken from the database first. */
    data class Open(
        val file: OttoFileItem,
    ) : OttoFilesIntent
}
