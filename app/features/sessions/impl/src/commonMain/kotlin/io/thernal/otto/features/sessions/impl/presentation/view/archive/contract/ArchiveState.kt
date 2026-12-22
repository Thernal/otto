package io.thernal.otto.features.sessions.impl.presentation.view.archive.contract

import androidx.compose.runtime.Immutable
import io.thernal.otto.features.sessions.impl.presentation.view.archive.model.ArchiveDay
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/**
 * [query] is what the field holds; [marks] the words of the search the rows are the results of, none while [days] is
 * the whole list. [count] is the number listed, [found] a search's; [unsearched] names the computers it did not
 * reach, and [hasFailed] says it reached none.
 */
@Immutable
data class ArchiveState(
    val query: String = "",
    val days: ImmutableList<ArchiveDay> = persistentListOf(),
    val marks: ImmutableList<String> = persistentListOf(),
    val count: Int = 0,
    val found: Int? = null,
    val unsearched: String = "",
    val isSearching: Boolean = false,
    val hasFailed: Boolean = false,
    val isLoaded: Boolean = false,
)
