package io.thernal.otto.desktop.desk

/**
 * A closed agent as the archive lists and opens it: the computer [macId] keeps it, [repo] is its repo's name and
 * [path] its checkout, [state] the one it closed in as the protocol writes it, [hit] what a search matched in its chat.
 */
data class DeskClosed(
    val macId: String,
    val sessionId: String,
    val name: String? = null,
    val repo: String? = null,
    val path: String? = null,
    val branch: String? = null,
    val model: String? = null,
    val closedAt: Long? = null,
    val took: Long? = null,
    val state: String? = null,
    val result: String? = null,
    val checked: String? = null,
    val hit: String? = null,
) {
    val key: String get() = "$macId/$sessionId"
    val title: String get() = name ?: repo ?: sessionId
}
