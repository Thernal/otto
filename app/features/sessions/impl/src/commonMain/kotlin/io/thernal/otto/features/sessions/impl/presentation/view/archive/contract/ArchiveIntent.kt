package io.thernal.otto.features.sessions.impl.presentation.view.archive.contract

sealed interface ArchiveIntent {
    /** The search's words as typed; none shows the list again. */
    data class Query(
        val text: String,
    ) : ArchiveIntent

    /** Searches again after a failure. */
    data object Retry : ArchiveIntent
}
