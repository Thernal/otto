package io.thernal.otto.desktop.reply

/** A line of what an agent said: [raw] as it wrote it, which is what a comment quotes, and [text] as a terminal shows it, bare. */
data class ReplyLine(
    val raw: String,
    val text: String,
)

/** The lines of [message]; the empty ones and a code block's fences are none. */
fun replyLines(message: String): List<ReplyLine> = message.lines()
    .filter { it.isNotBlank() && !it.trimStart().startsWith(FENCE) }
    .map { raw -> ReplyLine(raw = raw.trim(), text = bare(raw.replace(HEADING, "").replace(LINK, "$1"))) }
    .filter { it.text.isNotEmpty() }

/**
 * Which of [lines] each of a terminal's [rows] shows, by its index; `null` for a row of something else. A row may be a
 * part of a line, as a terminal breaks a long one. The same words can stand on several lines, so the rows are matched
 * together: the lines go down the screen in their order, those next to each other first. The owner's own words and what
 * stands from the agent's input down are none of them.
 */
fun linesShown(
    rows: List<String>,
    lines: List<ReplyLine>,
): List<Int?> {
    // The best way down to each line, with the rows matched so far.
    val best = arrayOfNulls<Match>(lines.size)
    var above = -1
    val input = inputRow(rows) ?: rows.size
    rows.forEachIndexed { row, words ->
        val sought = if (row < input && !words.startsWith(OWNERS)) bare(words) else ""
        if (sought.isEmpty()) {
            if (words.isNotBlank()) above = row
            return@forEachIndexed
        }
        val matches = mutableListOf<Match>()
        var before: Match? = null
        lines.forEachIndexed { index, line ->
            val here = best[index]
            val goesOn = here?.takeIf { it.row == above && !it.isWhole }
            val isWhole = line.text == sought
            // A line begins with its first row, unless that one is above the screen.
            val isBegun = !isWhole && sought.length >= PART_LEAST && (if (above < 0) sought in line.text else line.text.startsWith(sought))
            if (isWhole || isBegun || goesOn != null && sought in line.text) {
                val next = best.getOrNull(index - 1)
                val ways = listOfNotNull(
                    before?.let { it to it.score },
                    next?.let { it to it.score + NEAR },
                    goesOn?.takeIf { !isWhole }?.let { it to it.score + NEAR },
                )
                val way = ways.maxByOrNull { it.second }
                matches += Match(row, index, isWhole, (way?.second ?: 0) + (if (isWhole) WHOLE else PART), way?.first)
            }
            if (here != null && here.score > (before?.score ?: 0)) before = here
        }
        matches.forEach { match -> if (match.score > (best[match.line]?.score ?: 0)) best[match.line] = match }
        above = row
    }
    val shown = arrayOfNulls<Int>(rows.size)
    var match = best.filterNotNull().maxByOrNull { it.score }
    while (match != null) {
        shown[match.row] = match.line
        match = match.before
    }
    return shown.toList()
}

private class Match(
    val row: Int,
    val line: Int,
    val isWhole: Boolean,
    val score: Int,
    val before: Match?,
)

/** A line's words alone: the terminal draws a message's sign, a list's, a table's edges and strong words its own way. */
private fun bare(text: String): String = text
    .replace(SIGN, "")
    .replace(EDGES, " ")
    .trim()
    .replace(BULLET, "")
    .replace(MARKS, "")
    .replace(SPACES, " ")

/** The message that carries [comments], a line's own words by the comment on it: the owner's [words] first when there are some. */
fun commentsMessage(
    comments: List<Pair<String, String>>,
    words: String = "",
): String {
    val quoted = comments.map { (line, comment) -> "> $line\n${comment.trim()}" }
    return (listOf(words.trim(), INTRO).filter { it.isNotEmpty() } + quoted).joinToString("\n\n")
}

/** The row where Claude Code's own input begins: the upper of the two rules around it; `null` when the screen has none. */
fun inputRow(rows: List<String>): Int? {
    val rules = rows.indices.filter { rows[it].trimStart().startsWith(RULE) }.takeLast(2)
    return rules.firstOrNull()?.takeIf { rules.size == 2 && rules[1] - it <= INPUT_MOST }
}

private const val FENCE = "```"
private const val INTRO = "On what you wrote:"
private const val PART_LEAST = 12
private const val NEAR = 2
private const val WHOLE = 3
private const val PART = 1
private const val INPUT_MOST = 20
private const val OWNERS = "❯"
private val RULE = "─".repeat(8)
private val HEADING = Regex("""^\s{0,3}#{1,6}\s+""")
private val LINK = Regex("""\[([^\]]+)]\([^)]+\)""")
private val SIGN = Regex("""^\s*[⏺●]\s+""")
private val MARKS = Regex("""[*`]""")
private val EDGES = Regex("""[|│]""")
private val BULLET = Regex("""^(?:[-+*•]|\d+[.)])\s+""")
private val SPACES = Regex("""\s+""")
