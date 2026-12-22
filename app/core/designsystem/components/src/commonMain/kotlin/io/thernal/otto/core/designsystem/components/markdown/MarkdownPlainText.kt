package io.thernal.otto.core.designsystem.components.markdown

/**
 * [markdown] as a preview line shows it, where [DsMarkdown] does not fit: no markup, a list item as `• `, a table
 * row's cells joined with ` · `, a block per line and no blank ones — as the Mac makes a notification's body.
 */
fun markdownPlainText(markdown: String): String {
    val lines = mutableListOf<String>()
    var isInCode = false
    markdown.lineSequence().forEach { line ->
        val trimmed = line.trim()
        when {
            trimmed.startsWith(FENCE) || trimmed.startsWith(TILDE_FENCE) -> isInCode = !isInCode

            isInCode -> lines += line.trimEnd()

            trimmed.matches(RULE) || trimmed.matches(TABLE_RULE) -> Unit

            trimmed.startsWith(TABLE_EDGE) ->
                lines += trimmed
                    .trim(TABLE_EDGE)
                    .split(TABLE_EDGE)
                    .joinToString(separator = CELL_SEPARATOR) { cell -> inline(cell.trim()) }

            else -> lines += inline(block(trimmed))
        }
    }
    return lines.filter(String::isNotBlank).joinToString(separator = "\n")
}

private fun block(line: String): String {
    val item = LIST_ITEM.find(line) ?: return line.replace(HEADING, "").replace(QUOTE, "")
    val marker = when (item.groupValues[TASK_GROUP].lowercase()) {
        TASK_OPEN -> BULLET + BOX_OPEN
        TASK_DONE -> BULLET + BOX_DONE
        else -> BULLET
    }
    return marker + line.substring(item.range.last + 1)
}

/** Code spans keep what is in them: `**` inside one is code, not bold. */
private fun inline(text: String): String {
    return text.split(CODE).mapIndexed { index, part ->
        if (index % 2 == 1) {
            part
        } else {
            INLINE.fold(part) { stripped, (pattern, replacement) -> stripped.replace(pattern, replacement) }
        }
    }.joinToString(separator = "")
}

private const val FENCE = "```"
private const val TILDE_FENCE = "~~~"
private const val TABLE_EDGE = '|'
private const val CELL_SEPARATOR = " · "
private const val BULLET = "• "
private const val BOX_OPEN = "☐ "
private const val BOX_DONE = "☑ "
private const val TASK_OPEN = "[ ]"
private const val TASK_DONE = "[x]"
private const val TASK_GROUP = 2
private const val CODE = '`'

private val RULE = Regex("""^([-*_]\s*){3,}$""")
private val TABLE_RULE = Regex("""^\|?\s*:?-{3,}:?\s*(\|\s*:?-{3,}:?\s*)*\|?$""")
private val HEADING = Regex("""^#{1,6}\s+""")
private val QUOTE = Regex("""^(>\s?)+""")
private val LIST_ITEM = Regex("""^([-*+]|\d+[.)])\s+(?:(\[[ xX]\])\s+)?""")
private val INLINE = listOf(
    Regex("""!\[([^\]]*)\]\([^)]*\)""") to "$1",
    Regex("""\[([^\]]+)\]\([^)]*\)""") to "$1",
    Regex("""\*\*(.+?)\*\*""") to "$1",
    Regex("""__(.+?)__""") to "$1",
    Regex("""~~(.+?)~~""") to "$1",
    Regex("""(?<![\w*])\*(?!\s)(.+?)(?<!\s)\*(?![\w*])""") to "$1",
    Regex("""(?<![\w_])_(?!\s)(.+?)(?<!\s)_(?![\w_])""") to "$1",
)
