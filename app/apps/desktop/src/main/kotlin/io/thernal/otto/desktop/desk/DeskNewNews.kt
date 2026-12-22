package io.thernal.otto.desktop.desk

/** What is said about a start, above its options; none while all is as the keys show. */
data class DeskNewNews(
    val title: String,
    val kind: DeskNewNewsKind,
    val text: String? = null,
)
