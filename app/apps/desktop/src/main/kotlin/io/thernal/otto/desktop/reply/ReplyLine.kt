package io.thernal.otto.desktop.reply

/** What a line of a reply is, as its markdown says. */
enum class ReplyKind {
    Heading,
    Text,
    Item,
    Code,
}

/**
 * A line of a reply: [raw] as the agent wrote it, which is what a comment quotes; [text] as it is read, its inline
 * markdown still in it, after [lead] — the terminal's own sign before a message, a list's before an item.
 */
data class ReplyLine(
    val raw: String,
    val text: String,
    val lead: String,
    val kind: ReplyKind,
    /** An empty line stands above it. */
    val isApart: Boolean,
    /** The first of a message: a reply is often several, with commands between them. */
    val isFirst: Boolean,
)

/** The lines of [messages], in order: the empty ones and a code block's fences are no lines of their own. */
fun replyLines(messages: List<String>): List<ReplyLine> = messages.flatMap(::linesOf)

private fun linesOf(message: String): List<ReplyLine> {
    val lines = mutableListOf<ReplyLine>()
    var isCode = false
    var isApart = true
    message.replace("\r\n", "\n").replace("\t", "    ").lines().forEach { raw ->
        val isFence = raw.trimStart().startsWith(FENCE)
        if (isFence) isCode = !isCode
        if (isFence || raw.isBlank()) {
            isApart = true
            return@forEach
        }
        val isFirst = lines.isEmpty()
        val line = if (isCode) ReplyLine(raw, raw.trimEnd(), CODE_LEAD, ReplyKind.Code, isApart, isFirst) else proseLine(raw, isApart, isFirst)
        lines += if (isFirst) line.copy(lead = MESSAGE_SIGN + line.lead) else line
        isApart = false
    }
    return lines
}

private fun proseLine(raw: String, isApart: Boolean, isFirst: Boolean): ReplyLine {
    HEADING.matchEntire(raw)?.let { return ReplyLine(raw, it.groupValues[1], "", ReplyKind.Heading, isApart, isFirst) }
    ITEM.matchEntire(raw)?.let { match ->
        val (indent, sign, text) = match.destructured
        val mark = if (sign.first().isDigit()) sign else "-"
        return ReplyLine(raw, text, "$indent$mark ", ReplyKind.Item, isApart, isFirst)
    }
    return ReplyLine(raw, raw.trim(), "", ReplyKind.Text, isApart, isFirst)
}

/** A stretch of a line's text: [text] without its markdown, in the look of [mark]. */
data class ReplySpan(val text: String, val mark: Mark) {
    enum class Mark {
        Plain,
        Strong,
        Code,
        Link,
    }
}

/** The line's text as it is read: `**strong**`, `` `code` `` and `[links](to)` without their signs. */
fun ReplyLine.spans(): List<ReplySpan> {
    if (kind == ReplyKind.Code) return listOf(ReplySpan(text, ReplySpan.Mark.Plain))
    val spans = mutableListOf<ReplySpan>()
    var at = 0
    INLINE.findAll(text).forEach { match ->
        if (match.range.first > at) spans += ReplySpan(text.substring(at, match.range.first), ReplySpan.Mark.Plain)
        val (strong, code, link) = match.destructured
        spans += when {
            strong.isNotEmpty() -> ReplySpan(strong.replace("`", ""), ReplySpan.Mark.Strong)
            code.isNotEmpty() -> ReplySpan(code, ReplySpan.Mark.Code)
            else -> ReplySpan(link, ReplySpan.Mark.Link)
        }
        at = match.range.last + 1
    }
    if (at < text.length) spans += ReplySpan(text.substring(at), ReplySpan.Mark.Plain)
    return spans
}

/**
 * The number of the line a terminal shows as [row], which may be only a part of it: a terminal breaks a long line. The
 * last such line, as the terminal shows its end first; `null` when the reply has none.
 */
fun lineShownAs(row: String, lines: List<ReplyLine>): Int? {
    val sought = bare(row)
    if (sought.isEmpty()) return null
    val texts = lines.map { line -> bare(line.lead + line.spans().joinToString("") { it.text }) }
    val whole = texts.indexOfLast { it == sought }
    val found = if (whole >= 0 || sought.length < PART_LEAST) whole else texts.indexOfLast { sought in it }
    return (found + 1).takeIf { it > 0 }
}

/** A line without what stands before its text and with single spaces: the terminal indents and marks its own way. */
private fun bare(text: String): String = text.replace(SIGN, "").trim().replace(BULLET, "").replace(SPACES, " ")

/**
 * The message that carries the comments on [numbers] of [lines]: the owner's [words] first when there are some, then
 * each line quoted with its comment under it.
 */
fun commentsMessage(lines: List<ReplyLine>, comments: Map<Int, String>, numbers: List<Int>, words: String = ""): String {
    val quoted = numbers.sorted().mapNotNull { number ->
        val line = lines.getOrNull(number - 1) ?: return@mapNotNull null
        val comment = comments[number]?.trim().orEmpty().ifEmpty { return@mapNotNull null }
        "> ${line.raw.trim()}\n$comment"
    }
    return (listOf(words.trim(), INTRO).filter { it.isNotEmpty() } + quoted).joinToString("\n\n")
}

private const val FENCE = "```"

/** Claude Code's sign before a message where the font has no ⏺, as the app's own has not. */
private const val MESSAGE_SIGN = "● "
private const val CODE_LEAD = "  "
private const val INTRO = "On your last reply:"
private const val PART_LEAST = 4
private val HEADING = Regex("""\s{0,3}#{1,6}\s+(.*?)\s*#*""")
private val ITEM = Regex("""(\s*)([-*+]|\d+[.)])\s+(.*\S)\s*""")
private val INLINE = Regex("""\*\*(.+?)\*\*|`([^`]+)`|\[([^\]]+)]\([^)]+\)""")
private val SIGN = Regex("""^\s*[⏺●]\s+""")
private val BULLET = Regex("""^(?:[-*+•]|\d+[.)])\s+""")
private val SPACES = Regex("""\s+""")
