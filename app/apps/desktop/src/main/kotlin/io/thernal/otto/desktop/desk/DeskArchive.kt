package io.thernal.otto.desktop.desk

/**
 * The archive's page. [listed] is every closed chat the computers send; [results] is a search's, with [marks] its
 * words, and `null` while the list is shown. [unsearched] names the computers a search did not reach, [hasFailed] says
 * it reached none. [selected] is the chat open beside the rows: its [lines], [before] where the older ones go on.
 */
data class DeskArchive(
    val query: String = "",
    /** Raised to search the same words again. */
    val attempt: Int = 0,
    val listed: List<DeskClosed> = emptyList(),
    val results: List<DeskClosed>? = null,
    val marks: List<String> = emptyList(),
    val computers: List<DeskComputer> = emptyList(),
    val isSearching: Boolean = false,
    val unsearched: String = "",
    val hasFailed: Boolean = false,
    val selected: DeskClosed? = null,
    val lines: List<DeskAgentLine> = emptyList(),
    val before: String? = null,
    val isLoaded: Boolean = false,
    val isLoading: Boolean = false,
    val problem: String? = null,
) {
    /** The rows shown, the last closed first. */
    val rows: List<DeskClosed> get() = (results ?: listed).sortedByDescending { it.closedAt ?: 0 }
}
