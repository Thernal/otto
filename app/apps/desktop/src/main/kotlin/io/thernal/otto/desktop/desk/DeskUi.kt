package io.thernal.otto.desktop.desk

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import io.thernal.otto.core.daemon.ChatReplyTo

/**
 * The window's transient state that a menu, a key or the palette must reach: the palette, the chat's search, the
 * renew question, the files put on the next message and the requests to focus a field. Nothing here
 * is remembered between runs (that is the layout's).
 */
class DeskUi {
    var isPaletteOpen: Boolean by mutableStateOf(false)
    var isSearching: Boolean by mutableStateOf(false)

    /** How many times a chat was asked to be shown; the window goes to the chat page on each. */
    var chatRequests: Int by mutableIntStateOf(0)
        private set

    /** The column's cursor, by row key; `null` while it stands on the open page's row. */
    var cursor: String? by mutableStateOf(null)

    /** The computer whose tab the column shows, by id; `null` for the first tab. Not remembered between runs. */
    var computer: String? by mutableStateOf(null)

    /** The agent whose subagents are listed in the dialog. */
    var subagents: DeskAgentRef? by mutableStateOf(null)

    /** How many times the column was asked to take the keys. */
    var columnRequests: Int by mutableIntStateOf(0)
        private set

    /** A narrow window shows the column in place of the page. */
    var isListShown: Boolean by mutableStateOf(false)

    /** The computer whose load the Load page shows, once chosen in its head; else the column's tab's. */
    var loadComputer: String? by mutableStateOf(null)

    /** The agent whose facts are shown. */
    var info: DeskAgentRef? by mutableStateOf(null)

    /** The question before an agent is cleared or closed. */
    var confirm: DeskAgentConfirm? by mutableStateOf(null)

    /** The agent just cleared and those listed then, until its new session shows. */
    var cleared: Pair<DeskAgentItem, Set<DeskAgentRef>>? by mutableStateOf(null)

    /** Otto's unsent words, and what its chat is searched for: both outlive the chat page while another is shown. */
    val ottoDraft: MutableState<String> = mutableStateOf("")
    var ottoQuery: String by mutableStateOf("")

    /** The folder whose name is being typed, by key. */
    var renaming: String? by mutableStateOf(null)

    /** Each agent's unsent words: what is written for one never goes to another. */
    private val drafts = mutableMapOf<DeskAgentRef, MutableState<String>>()

    fun draftOf(ref: DeskAgentRef): MutableState<String> = drafts.getOrPut(ref) { mutableStateOf("") }

    /** Each agent's files put on its next message. */
    private val agentFiles = mutableMapOf<DeskAgentRef, SnapshotStateList<DeskOutgoing>>()

    fun filesOf(ref: DeskAgentRef): SnapshotStateList<DeskOutgoing> = agentFiles.getOrPut(ref) { mutableStateListOf() }

    fun focusColumn() {
        columnRequests++
    }

    /** The window is narrow: set by the window as it measures itself. */
    var isNarrow: Boolean by mutableStateOf(false)
    var isRenewAsked: Boolean by mutableStateOf(false)

    /** The composer should take the focus when it is next drawn. */
    var isComposerFocusWanted: Boolean by mutableStateOf(false)

    /** How many times the search was asked for: the field takes the focus on each. */
    var searchRequests: Int by mutableIntStateOf(0)
        private set

    /** The files put on the next message, kept as the layout changes. */
    val outgoing: SnapshotStateList<DeskOutgoing> = mutableStateListOf()

    /** Files are dragged over the chat. */
    var isDropping: Boolean by mutableStateOf(false)

    /** The message the next one answers, shown as the chip above the composer; belongs to the chat it was started in. */
    var reply: ChatReplyTo? by mutableStateOf(null)
        private set

    /** How many replies were started: the composer takes the focus on each, even for the same message. */
    var replyStarts: Int by mutableIntStateOf(0)
        private set

    /** Starts answering [quote]; one at a time, the last replaces the one before. */
    fun startReply(quote: ChatReplyTo) {
        reply = quote
        replyStarts++
    }

    fun cancelReply() {
        reply = null
    }

    /** Shows Otto's chat. */
    fun openChat() {
        isListShown = false
        cursor = null
        chatRequests++
    }

    fun openSearch() {
        isSearching = true
        openChat()
        searchRequests++
    }

    fun focusComposer() {
        openChat()
        isComposerFocusWanted = true
    }
}
