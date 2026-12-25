package io.thernal.otto.core.protocol.reply

/** The lines of [message]; the empty ones and a code block's fences are none. */
fun replyLines(message: String): List<ReplyLine> = message.lines()
    .filter { it.isNotBlank() && !it.trimStart().startsWith(FENCE) }
    .map { raw -> ReplyLine(raw = raw.trim(), text = bare(raw.replace(HEADING, "").replace(LINK, "$1"))) }
    .filter { it.text.isNotEmpty() }

/**
 * Which of [lines] each of a terminal's [rows] shows, by its index; `null` for a row of something else. A row may be a
 * part of a line, as a terminal breaks a long one. The same words can stand on several lines, so the rows are matched
 * together: the lines go down the screen in their order, those next to each other first. The owner's own words and what
 * stands from [input] down, the row where the agent's input begins, are none of them.
 */
fun linesShown(
    rows: List<String>,
    lines: List<ReplyLine>,
    input: Int = inputRow(rows) ?: rows.size,
): List<Int?> {
    // The best way down to each line, with the rows matched so far.
    val best = arrayOfNulls<Match>(lines.size)
    var above: Int? = null
    rows.forEachIndexed { row, words ->
        val sought = if (row < input && !words.startsWith(OWNERS)) {
            bare(words)
        } else {
            ""
        }
        if (sought.isNotEmpty()) {
            matchesOf(row = row, sought = sought, above = above, lines = lines, best = best).forEach { match ->
                if (match.score > best[match.line].orNone()) {
                    best[match.line] = match
                }
            }
        }
        if (words.isNotBlank()) {
            above = row
        }
    }
    val shown = arrayOfNulls<Int>(rows.size)
    generateSequence(best.filterNotNull().maxByOrNull { match -> match.score }) { match -> match.before }
        .forEach { match -> shown[match.row] = match.line }
    return shown.toList()
}

/** Each of [lines] the [row] may show, by the best way there: [best] is what the rows over it came to, [above] the last of them. */
private fun matchesOf(
    row: Int,
    sought: String,
    above: Int?,
    lines: List<ReplyLine>,
    best: Array<Match?>,
): List<Match> {
    val matches = mutableListOf<Match>()
    var before: Match? = null
    lines.forEachIndexed { index, line ->
        val here = best[index]
        val isWhole = line.text == sought
        val goesOn = here?.takeIf { match -> !isWhole && match.row == above && !match.isWhole && sought in line.text }
        if (isWhole || goesOn != null || line.isBegunBy(sought = sought, isTop = above == null)) {
            val way = bestOf(before = before, beside = best.getOrNull(index - 1), goesOn = goesOn)
            matches += Match(
                row = row,
                line = index,
                isWhole = isWhole,
                score = way.second + if (isWhole) {
                    WHOLE
                } else {
                    PART
                },
                before = way.first,
            )
        }
        if (here.orNone() > before.orNone()) {
            before = here
        }
    }
    return matches
}

/** A line begins with its first row, unless that one is over the screen's top. */
private fun ReplyLine.isBegunBy(
    sought: String,
    isTop: Boolean,
): Boolean {
    return when {
        sought.length < PART_LEAST -> false
        isTop -> sought in text
        else -> text.startsWith(sought)
    }
}

/** The way with the most behind it: from the line [beside], or on in the same line, it counts for more. */
private fun bestOf(
    before: Match?,
    beside: Match?,
    goesOn: Match?,
): Pair<Match?, Int> {
    return listOfNotNull(
        before?.let { match -> match to match.score },
        beside?.let { match -> match to match.score + NEAR },
        goesOn?.let { match -> match to match.score + NEAR },
    )
        .maxByOrNull { (_, score) -> score }
        ?: Pair(first = null, second = 0)
}

private class Match(
    val row: Int,
    val line: Int,
    val isWhole: Boolean,
    val score: Int,
    val before: Match?,
)

private fun Match?.orNone(): Int {
    return this?.score ?: 0
}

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
