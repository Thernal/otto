package io.thernal.otto.features.sessions.impl.presentation.view.group.model

import io.thernal.otto.core.designsystem.components.ot.terminal.OtTerminalTyped
import kotlin.math.abs

/**
 * What goes to the agents' terminals, in the order it was typed: a few sends of a kind at a time, each on its way before
 * the last one's answer, and what comes while they all are joins into the next. Kept until it shows on the screen, for
 * [typed]: once a frame that holds it is here.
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
    private val flying = mutableListOf<Item>()
    private val sent = mutableListOf<Sent>()

    /** Each terminal's last frame, and the last one that moved its cursor. */
    private val shownAt = mutableMapOf<String, Long>()
    private val movedAt = mutableMapOf<String, Long>()

    /** Whether nothing is on its way. */
    val isLanded: Boolean get() = flying.isEmpty()

    /** Whether a scroll waits or is on its way. */
    val isScrolling: Boolean get() = (waiting + flying).any { item -> item is Item.Scroll }

    fun add(item: Item) {
        val joined = waiting.lastOrNull()?.joinedBy(item)
        if (joined == null) {
            waiting += item
        } else {
            waiting[waiting.lastIndex] = joined
        }
    }

    /**
     * The next to send, `null` when it has to wait for what is on its way: [landed] says that it no longer is. Text
     * stays known as sent until [forget].
     */
    fun next(): Item? {
        val item = waiting.firstOrNull()?.takeIf { next -> flying.isEmpty() || next.canFollow() } ?: return null
        waiting.removeFirst()
        flying += item
        if (item is Item.Input) {
            sent += Sent(item = item)
        }
        return item
    }

    /** [item] got its answer, or never will. */
    fun landed(item: Item) {
        flying.removeAll { known -> known === item }
    }

    /**
     * Text goes right behind text, a scroll behind a scroll; what stands alone waits until all before it was typed, and
     * holds what is after.
     */
    private fun Item.canFollow(): Boolean {
        val all = flying + this
        return flying.size < FLYING_MOST && all.all { item -> item.sessionId == sessionId } &&
            (all.all { item -> item is Item.Input && !item.text.isAlone() } || all.all { item -> item is Item.Scroll })
    }

    /** Its computer typed [item] at [at]; the frame that shows it may be here already. */
    fun taken(
        item: Item,
        at: Long?,
    ) {
        sent.firstOrNull { known -> known.item === item }?.takenAt = at
        forgetShown(sessionId = item.sessionId)
    }

    /**
     * The terminal of [sessionId] as it was at [at] is on the screen; [by]: how many cells its cursor went along its
     * line, `null` when it went elsewhere.
     */
    fun shown(
        sessionId: String,
        at: Long,
        hasMoved: Boolean,
        by: Int? = null,
    ) {
        shownAt[sessionId] = at
        if (hasMoved && !hasDrawn(sessionId = sessionId, by = by)) {
            movedAt[sessionId] = at
        }
        forgetShown(sessionId = sessionId)
    }

    /** Whether the first sends are just what moved the cursor [by] cells: they are drawn, those after them not yet. */
    private fun hasDrawn(
        sessionId: String,
        by: Int?,
    ): Boolean {
        val known = sent.filter { sent -> sent.item.sessionId == sessionId }
        var cells = 0
        known.forEachIndexed { index, sent ->
            cells += sent.item.text.cells() ?: return false
            if (cells == by) {
                this.sent.removeAll(known.take(index + 1))
                return true
            }
        }
        return false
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
    fun typed(sessionId: String?): OtTerminalTyped {
        val line = Line()
        (sent.map { known -> known.item } + waiting.filterIsInstance<Item.Input>())
            .filter { item -> item.sessionId == sessionId }
            .forEach { item -> line.type(item.text) }
        return line.typed()
    }

    /** One send for both, or none when they go apart: an Enter sent with the text before it is taken for a paste. */
    private fun Item.joinedBy(next: Item): Item? {
        return when {
            sessionId != next.sessionId -> null

            this is Item.Input && next is Item.Input && !text.isAlone() && !next.text.isAlone() -> copy(
                text = text + next.text,
            )

            this is Item.Scroll && next is Item.Scroll -> copy(
                steps = steps + next.steps,
            ).takeIf { joined -> joined.steps != 0 && abs(joined.steps) <= SCROLL_MOST }

            else -> null
        }
    }
}

/** An Enter, a lone Escape (with a letter after it, it would be Alt), and a paste. */
private fun String.isAlone(): Boolean {
    return any { char -> char == '\r' || char == '\n' } || endsWith(ESCAPE) || Alt.matches(this)
}

/** How many cells further the cursor is once this is typed; `null` for what is more than text and Backspaces. */
private fun String.cells(): Int? {
    var cells = 0
    forEach { char ->
        when {
            char == BACKSPACE -> cells -= 1
            char < ' ' -> return null
            !char.isLowSurrogate() -> cells += 1
        }
    }
    return cells
}

/** A prompt's line from its cursor on, as it will be once everything was typed. */
private class Line {
    private val text = StringBuilder()
    private var back = 0
    private var isKnown = true

    /** A Backspace takes one back, of the frame's own too; what cannot be foretold starts the line over. */
    fun type(typed: String) {
        typed.forEach { char ->
            when {
                char == BACKSPACE && text.isNotEmpty() -> takeBack()

                char == BACKSPACE -> if (isKnown) {
                    back += 1
                }

                char < ' ' -> {
                    text.clear()
                    back = 0
                    isKnown = false
                    return
                }

                else -> text.append(char)
            }
        }
    }

    fun typed(): OtTerminalTyped = OtTerminalTyped(text = text.toString(), back = back)

    private fun takeBack() {
        val isPair = text.last().isLowSurrogate() && text.length > 1
        text.deleteAt(text.lastIndex)
        if (isPair) {
            text.deleteAt(text.lastIndex)
        }
    }
}

private val Alt = Regex("\u001b[^\\[].*")
private const val ESCAPE = '\u001b'
private const val BACKSPACE = '\u007f'

/** A program has drawn what a key did within this, in milliseconds. */
private const val ANSWERS_WITHIN = 300L

/** The most sends on their way at once: enough for quick typing over a slow network, few enough to join the rest. */
private const val FLYING_MOST = 4

/** The most lines its computer scrolls at once. */
internal const val SCROLL_MOST = 50
