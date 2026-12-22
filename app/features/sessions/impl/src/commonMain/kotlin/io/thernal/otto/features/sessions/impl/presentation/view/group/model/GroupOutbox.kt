package io.thernal.otto.features.sessions.impl.presentation.view.group.model

/**
 * What goes to the agents' terminals, one send after another, so that it arrives in the order it was typed: what comes
 * while one is on its way joins into the next. Kept until it shows on the screen, for [typed]: once a frame drawn after
 * its computer took it is here.
 */
internal class GroupOutbox {
    sealed interface Item {
        val sessionId: String

        data class Input(
            override val sessionId: String,
            val text: String,
        ) : Item

        data class Scroll(
            override val sessionId: String,
            val steps: Int,
        ) : Item
    }

    /** [takenAt]: when its computer typed it, by that computer's clock, as a frame's time is. */
    private class Sent(
        val item: Item.Input,
        var takenAt: Long? = null,
    )

    private val waiting = ArrayDeque<Item>()
    private val sent = mutableListOf<Sent>()

    /** Each terminal's last frame, and the last one that moved its cursor. */
    private val shownAt = mutableMapOf<String, Long>()
    private val movedAt = mutableMapOf<String, Long>()

    fun add(item: Item) {
        val joined = waiting.lastOrNull()?.joinedBy(item)
        if (joined == null) {
            waiting += item
        } else {
            waiting[waiting.lastIndex] = joined
        }
    }

    /** The next to send; text stays known as sent until [forget]. */
    fun next(): Item? {
        return waiting.removeFirstOrNull()?.also { item ->
            if (item is Item.Input) {
                sent += Sent(item = item)
            }
        }
    }

    /** Its computer typed [item] at [at]; the frame that shows it may be here already. */
    fun taken(
        item: Item,
        at: Long?,
    ) {
        sent.firstOrNull { known -> known.item === item }?.takenAt = at
        forgetShown(sessionId = item.sessionId)
    }

    /** The terminal of [sessionId] as it was at [at] is on the screen. */
    fun shown(
        sessionId: String,
        at: Long,
        hasMoved: Boolean,
    ) {
        shownAt[sessionId] = at
        if (hasMoved) {
            movedAt[sessionId] = at
        }
        forgetShown(sessionId = sessionId)
    }

    /** It never will show. */
    fun forget(item: Item) {
        sent.removeAll { known -> known.item === item }
    }

    /** A frame may be drawn between the key and its program's answer: one with the cursor in place counts only later. */
    private fun forgetShown(sessionId: String) {
        val moved = movedAt[sessionId] ?: Long.MIN_VALUE
        val shown = shownAt[sessionId] ?: Long.MIN_VALUE
        sent.removeAll { known ->
            val takenAt = known.takenAt
            known.item.sessionId == sessionId && takenAt != null &&
                (moved >= takenAt || shown >= takenAt + ANSWERS_WITHIN)
        }
    }

    fun clear() {
        waiting.clear()
        sent.clear()
    }

    /** What was typed at [sessionId]'s terminal and its screen does not show yet, as it will look there. */
    fun typed(sessionId: String?): String {
        val line = StringBuilder()
        (sent.map { known -> known.item } + waiting.filterIsInstance<Item.Input>())
            .filter { item -> item.sessionId == sessionId }
            .forEach { item -> line.type(item.text) }
        return line.toString()
    }

    /** One send for both, or none when they go apart: an Enter sent with the text before it is taken for a paste. */
    private fun Item.joinedBy(next: Item): Item? {
        return when {
            sessionId != next.sessionId -> null

            this is Item.Input && next is Item.Input && !text.isAlone() && !next.text.isAlone() -> copy(
                text = text + next.text,
            )

            this is Item.Scroll && next is Item.Scroll -> copy(
                steps = (steps + next.steps).coerceIn(-SCROLL_MOST, SCROLL_MOST),
            ).takeIf { joined -> joined.steps != 0 }

            else -> null
        }
    }
}

/** An Enter, a lone Escape (with a letter after it, it would be Alt), and a paste. */
private fun String.isAlone(): Boolean {
    return any { char -> char == '\r' || char == '\n' } || endsWith(ESCAPE) || Alt.matches(this)
}

/** Writes [text] as a prompt would: a Backspace takes one back, what cannot be foretold starts it over. */
private fun StringBuilder.type(text: String) {
    text.forEach { char ->
        when {
            char == BACKSPACE -> if (isNotEmpty()) {
                deleteAt(lastIndex)
            }

            char < ' ' -> {
                clear()
                return
            }

            else -> append(char)
        }
    }
}

private val Alt = Regex("\u001b[^\\[].*")
private const val ESCAPE = '\u001b'
private const val BACKSPACE = '\u007f'

/** A program has drawn what a key did within this, in milliseconds. */
private const val ANSWERS_WITHIN = 300L

/** The most steps its computer takes at once. */
internal const val SCROLL_MOST = 50
