package io.thernal.otto.core.protocol

/**
 * What an `event` line of Otto's chat says, read from the daemon's text (its `tell_event`): a worker's report, a
 * worker's last message, a moment of the task, or nothing worth a line. The daemon's "Worker <id> in <project>
 * (<session>) finished its turn" head is never shown: a report is its lines, a moment is said as "Worker …".
 */
sealed interface ChatEvent {
    /** A turn that ended with a REPORT: its [state] word, Otto's [question] when it asks, and what [changed]. */
    data class Report(
        val state: String,
        val question: String?,
        val changed: List<String>,
        val verified: String?,
    ) : ChatEvent

    /** A turn that ended without a REPORT: the worker's last message, as it wrote it. */
    data class LastMessage(val text: String) : ChatEvent

    /** One line on the task: a worker asked, failed, ended or stalled; the task closed. */
    data class Moment(val text: String) : ChatEvent

    /** A turn that ended still working with nothing to say. */
    data object Noise : ChatEvent

    companion object {
        /** [text] of an event, as the daemon wrote it. */
        fun of(text: String): ChatEvent {
            val head = WORKER.matchEntire(text.trim())
            if (head == null) {
                return Moment(text = text.trim().lineSequence().first())
            }
            val rest = head.groupValues[1]
            return when {
                rest.startsWith(LAST_MESSAGE) -> LastMessage(text = rest.removePrefix(LAST_MESSAGE).trim())
                rest.startsWith(REPORTED) -> report(rendered = rest.removePrefix(REPORTED))
                else -> Moment(text = "Worker " + rest.lineSequence().first().trim())
            }
        }

        private fun report(rendered: String): ChatEvent {
            val lines = rendered.lines().map(String::trim).filter(String::isNotEmpty)
            val state = lines.firstOrNull().orEmpty()
            val fields = lines.drop(1)
            val question = fields.field(QUESTION)
            val changed = fields.filter { line -> line.startsWith(CHANGED) }.map { line -> line.removePrefix(CHANGED) }
            val verified = fields.field(VERIFIED)?.takeUnless { said -> said == NOT_SAID }
            if (state == WORKING && question == null && changed.isEmpty()) {
                return Noise
            }
            return Report(state = state, question = question, changed = changed, verified = verified)
        }

        private fun List<String>.field(key: String): String? {
            return firstOrNull { line -> line.startsWith(key) }?.removePrefix(key)?.trim()
        }
    }
}

/**
 * The daemon's `Worker <id> in <project> (<session id>) ` before what happened, which runs over several lines:
 * `[\s\S]` is any character, a line break too — common Kotlin has no `DOT_MATCHES_ALL`.
 */
private val WORKER = Regex(pattern = "^Worker [0-9a-f]{8} in .+? \\([0-9a-f-]{36}\\) ([\\s\\S]*)$")
private const val LAST_MESSAGE = "finished its turn. Its last message:"
private const val REPORTED = "finished its turn: "
private const val QUESTION = "question:"
private const val VERIFIED = "verified:"
private const val CHANGED = "- "
private const val WORKING = "working"
private const val NOT_SAID = "not said"
