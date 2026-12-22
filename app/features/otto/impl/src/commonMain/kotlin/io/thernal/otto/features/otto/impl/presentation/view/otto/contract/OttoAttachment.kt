package io.thernal.otto.features.otto.impl.presentation.view.otto.contract

import io.thernal.otto.features.otto.impl.domain.model.OttoUpload

/** A file on the draft and where its upload to Storage stands. */
data class OttoAttachment(
    val file: OttoUpload,
    val status: OttoUploadStatus,
)

sealed interface OttoUploadStatus {
    /** [progress] is the fraction sent, 0 to 1. */
    data class Uploading(
        val progress: Float,
    ) : OttoUploadStatus

    /** In Storage: the message may go. */
    data object Uploaded : OttoUploadStatus

    /** Did not go: Retry starts it over. */
    data object Failed : OttoUploadStatus
}
