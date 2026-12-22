package io.thernal.otto.features.otto.impl.presentation.view.otto.file.contract

import io.thernal.otto.features.otto.impl.presentation.view.otto.file.model.OttoFileItem

sealed interface OttoFilesEffect {
    /** [file] is on the phone at [path]: to be shown. */
    data class Opened(
        val file: OttoFileItem,
        val path: String,
    ) : OttoFilesEffect

    /** [isCorrupt]: what came was not the file; else it could not be read. */
    data class NotOpened(
        val isCorrupt: Boolean,
    ) : OttoFilesEffect
}
