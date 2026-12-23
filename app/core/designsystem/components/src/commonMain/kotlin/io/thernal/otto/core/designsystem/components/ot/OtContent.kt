package io.thernal.otto.core.designsystem.components.ot

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import io.thernal.otto.core.designsystem.foundation.ot.OtColors
import io.thernal.otto.core.designsystem.foundation.ot.OtSpace
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
import io.thernal.otto.core.designsystem.foundation.ot.OtType

/**
 * `<ot-ask-card>`: an agent's question, permission or failure where it can be answered: its glyph, its name and where it
 * runs ([onOpen] opens its terminal, [onMenu] on a long press), what it asks, the command a permission runs, and the
 * agent's own answers.
 */
@Composable
fun OtAskCard(
    state: OtStateKind,
    title: String,
    where: String,
    ask: String,
    answers: List<OtAction>,
    modifier: Modifier = Modifier,
    code: String? = null,
    onOpen: (() -> Unit)? = null,
    onMenu: (() -> Unit)? = null,
) {
    val colors = OtTheme.colors
    val metrics = OtTheme.metrics
    val type = OtTheme.type
    val shape = RoundedCornerShape(metrics.radiusLg)
    Column(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(color = colors.background05, shape = shape)
            .border(width = Hairline, color = colors.border02, shape = shape)
            .padding(start = OtSpace.s12, end = OtSpace.s12, top = OtSpace.s4, bottom = OtSpace.s12),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(
                    enabled = onOpen != null || onMenu != null,
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    role = Role.Button,
                    onLongClick = onMenu,
                    onClick = { onOpen?.invoke() },
                )
                .padding(top = OtSpace.s8, bottom = OtSpace.s6),
            horizontalArrangement = Arrangement.spacedBy(OtSpace.s10),
            verticalAlignment = Alignment.Top,
        ) {
            OtState(state)
            Column(Modifier.weight(1f)) {
                OtText(text = title, style = type.body.copy(color = colors.content01))
                OtText(text = where, style = type.small.copy(color = colors.content05))
            }
        }
        BasicText(text = ask, style = type.body.copy(color = colors.content01))
        if (!code.isNullOrBlank()) {
            BasicText(
                text = code,
                style = type.code.copy(color = colors.content02),
                modifier = Modifier
                    .padding(top = OtSpace.s8)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(metrics.radiusSm))
                    .background(colors.overlay05)
                    .padding(horizontal = OtSpace.s10, vertical = OtSpace.s8),
            )
        }
        if (answers.isNotEmpty()) {
            OtActions(actions = answers, modifier = Modifier.padding(top = OtSpace.s12))
        }
    }
}

/** `<ot-chat>`'s owner's words: at the right, on a quiet ground, at most four fifths of the width. */
@Composable
fun OtChatMine(
    text: String,
    modifier: Modifier = Modifier,
) {
    val colors = OtTheme.colors
    val shape = RoundedCornerShape(OtTheme.metrics.radiusMd)
    BoxWithConstraints(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
        SelectionContainer {
            BasicText(
                text = text,
                style = OtTheme.type.read.copy(color = colors.content01),
                modifier = Modifier
                    .widthIn(max = maxWidth * 0.8f)
                    .clip(shape)
                    .background(color = colors.overlay07, shape = shape)
                    .padding(horizontal = OtSpace.s12, vertical = OtSpace.s6),
            )
        }
    }
}

/** `<ot-chat>`'s answer: plain words at the left, rows under them ([rows]: what it started, what waits). */
@Composable
fun OtChatIts(
    text: AnnotatedString,
    modifier: Modifier = Modifier,
    rows: (@Composable ColumnScope.() -> Unit)? = null,
) {
    Column(modifier.fillMaxWidth().padding(horizontal = OtSpace.s10)) {
        SelectionContainer { BasicText(text = text, style = OtTheme.type.read.copy(color = OtTheme.colors.content02)) }
        if (rows != null) {
            Column(modifier = Modifier.padding(top = OtSpace.s6).padding(horizontal = 0.dp), content = rows)
        }
    }
}

/** `<ot-link-card>`: a link that waits for a look, with the key that opens it outside. */
@Composable
fun OtLinkCard(
    title: String,
    line: String?,
    url: String,
    modifier: Modifier = Modifier,
    open: (@Composable () -> Unit)? = null,
) {
    val colors = OtTheme.colors
    val type = OtTheme.type
    Column(
        modifier = modifier.padding(OtSpace.s24),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(space = OtSpace.s6, alignment = Alignment.CenterVertically),
    ) {
        BasicText(text = title, style = type.title.copy(color = colors.content01, textAlign = TextAlign.Center))
        if (!line.isNullOrBlank()) {
            BasicText(
                text = line,
                style = type.body.copy(color = colors.content05, textAlign = TextAlign.Center),
            )
        }
        BasicText(
            text = url,
            style = type.code.copy(
                fontSize = type.small.fontSize,
                color = colors.content05,
                textAlign = TextAlign.Center,
            ),
        )
        if (open != null) {
            Box(Modifier.padding(top = OtSpace.s14)) { open() }
        }
    }
}

/**
 * `<ot-document>`: a file that waits for a look, read at 14 on 22. Markdown's headings, paragraphs, lists, quotes and
 * code are drawn; the rest is said as it is written.
 */
@Composable
fun OtDocument(
    markdown: String,
    modifier: Modifier = Modifier,
) {
    val colors = OtTheme.colors
    val type = OtTheme.type
    val metrics = OtTheme.metrics
    val blocks = remember(markdown) { markdownBlocks(markdown) }
    SelectionContainer {
        Column(
            modifier
                .widthIn(max = 680.dp)
                .padding(
                    horizontal = if (OtTheme.isPhone) {
                        OtSpace.s20
                    } else {
                        OtSpace.s24
                    },
                    vertical = if (OtTheme.isPhone) {
                        OtSpace.s16
                    } else {
                        OtSpace.s32
                    },
                ),
        ) {
            blocks.forEachIndexed { index, block ->
                when (block) {
                    is MdBlock.Heading -> BasicText(
                        text = inline(text = block.text, colors = colors, type = type),
                        style = if (block.level == 1) {
                            type.title.copy(
                                color = colors.content01,
                            )
                        } else {
                            type.read.copy(color = colors.content01, fontWeight = OtType.Semibold)
                        },
                        modifier = Modifier.padding(
                            top = if (index == 0) {
                                0.dp
                            } else if (block.level == 1) {
                                OtSpace.s16
                            } else {
                                OtSpace.s24
                            },
                            bottom = if (block.level == 1) {
                                OtSpace.s12
                            } else {
                                OtSpace.s6
                            },
                        ),
                    )

                    is MdBlock.Paragraph -> BasicText(
                        text = inline(text = block.text, colors = colors, type = type),
                        style = type.read.copy(color = colors.content02),
                        modifier = Modifier.padding(
                            top = if (index == 0) {
                                0.dp
                            } else {
                                OtSpace.s8
                            },
                        ),
                    )

                    is MdBlock.Item -> Row(Modifier.padding(top = OtSpace.s4, start = (block.depth * 16).dp)) {
                        Box(
                            Modifier.padding(
                                start = OtSpace.s4,
                                end = OtSpace.s10,
                                top = 9.dp,
                            ).size(OtSpace.s4).clip(CircleShape).background(colors.content05),
                        )
                        BasicText(
                            text = inline(text = block.text, colors = colors, type = type),
                            style = type.read.copy(color = colors.content02),
                        )
                    }

                    is MdBlock.Quote -> BasicText(
                        text = inline(text = block.text, colors = colors, type = type),
                        style = type.read.copy(color = colors.content05),
                        modifier = Modifier.padding(top = OtSpace.s8).padding(start = OtSpace.s12),
                    )

                    is MdBlock.Code -> BasicText(
                        text = block.text,
                        style = type.code.copy(color = colors.content02),
                        modifier = Modifier
                            .padding(top = OtSpace.s8)
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(metrics.radiusSm))
                            .background(colors.overlay05)
                            .padding(horizontal = OtSpace.s10, vertical = OtSpace.s8),
                    )
                }
            }
        }
    }
}

/** A block of Markdown, as [OtDocument] draws it. */
sealed interface MdBlock {
    data class Heading(val level: Int, val text: String) : MdBlock

    data class Paragraph(val text: String) : MdBlock

    data class Item(val depth: Int, val text: String) : MdBlock

    data class Quote(val text: String) : MdBlock

    data class Code(val text: String) : MdBlock
}

/** [markdown] in blocks: `#` headings, `-`, `*` and `1.` items, `>` quotes, fenced code, paragraphs by blank lines. */
fun markdownBlocks(markdown: String): List<MdBlock> {
    val blocks = mutableListOf<MdBlock>()
    val paragraph = mutableListOf<String>()
    fun flush() {
        if (paragraph.isNotEmpty()) {
            blocks += MdBlock.Paragraph(paragraph.joinToString(" "))
        }
        paragraph.clear()
    }
    val lines = markdown.replace("\r\n", "\n").lines()
    var i = 0
    while (i < lines.size) {
        val line = lines[i]
        val trimmed = line.trimStart()
        val block = lineBlock(line)
        when {
            trimmed.startsWith(FENCE) -> {
                flush()
                val code = lines.drop(i + 1).takeWhile { !it.trimStart().startsWith(FENCE) }
                blocks += MdBlock.Code(code.joinToString("\n").trimEnd())
                i += code.size + 1
            }

            block != null -> {
                flush()
                blocks += block
            }

            trimmed.isBlank() -> flush()

            else -> paragraph += trimmed
        }
        i++
    }
    flush()
    return blocks
}

/** The block a line is on its own: a heading, an item or a quote; `null` for a paragraph's line. */
private fun lineBlock(line: String): MdBlock? {
    val trimmed = line.trimStart()
    return when {
        trimmed.startsWith("#") -> {
            val level = trimmed.takeWhile { it == '#' }.length
            MdBlock.Heading(level = level.coerceAtMost(2), text = trimmed.drop(level).trim())
        }

        LIST_MARK.containsMatchIn(trimmed) -> MdBlock.Item(
            depth = (line.length - trimmed.length) / 2,
            text = trimmed.replaceFirst(regex = LIST_MARK, replacement = ""),
        )

        trimmed.startsWith(">") -> MdBlock.Quote(trimmed.trimStart('>').trim())

        else -> null
    }
}

/** Markdown's inline marks: `code`, **strong**, *emphasis*, [links](…) as their words. */
private fun inline(
    text: String,
    colors: OtColors,
    type: OtType,
): AnnotatedString = buildAnnotatedString {
    var i = 0
    while (i < text.length) {
        val c = text[i]
        when {
            c == '`' && text.indexOf(char = '`', startIndex = i + 1) > i -> {
                val end = text.indexOf(char = '`', startIndex = i + 1)
                withStyle(
                    SpanStyle(fontFamily = type.mono, background = colors.overlay06),
                ) { append(text.substring(startIndex = i + 1, endIndex = end)) }
                i = end + 1
            }

            text.startsWith("**", i) && text.indexOf(string = "**", startIndex = i + 2) > i -> {
                val end = text.indexOf(string = "**", startIndex = i + 2)
                withStyle(
                    SpanStyle(fontWeight = FontWeight.SemiBold, color = colors.content01),
                ) { append(text.substring(startIndex = i + 2, endIndex = end)) }
                i = end + 2
            }

            c == '[' && text.indexOf(
                string = "](",
                startIndex = i,
            ) > i && text.indexOf(char = ')', startIndex = text.indexOf(string = "](", startIndex = i)) > i -> {
                val mid = text.indexOf(string = "](", startIndex = i)
                val end = text.indexOf(char = ')', startIndex = mid)
                withStyle(
                    SpanStyle(color = colors.interactive03, textDecoration = TextDecoration.None),
                ) { append(text.substring(startIndex = i + 1, endIndex = mid)) }
                i = end + 1
            }

            else -> {
                append(c)
                i++
            }
        }
    }
}

/**
 * `<ot-terminal>` for a terminal Otto cannot attach: its screen as text ([text], with ANSI colours), in the terminal's
 * own colours and face; the phone's, and the computer's for an agent on another computer.
 */
@Composable
fun OtTerminalText(
    text: String,
    modifier: Modifier = Modifier,
) {
    val colors = OtTheme.colors
    val styled = remember(text, colors) { ansiText(text = text.trimEnd('\n', ' '), colors = colors) }
    SelectionContainer(modifier) {
        BasicText(
            text = styled,
            style = OtTheme.type.code.copy(color = colors.content02),
            modifier = Modifier.fillMaxWidth().padding(
                horizontal = OtSpace.s16,
                vertical = if (OtTheme.isPhone) {
                    OtSpace.s12
                } else {
                    OtSpace.s14
                },
            ),
        )
    }
}

private const val FENCE = "```"
private val LIST_MARK = Regex("^([-*+]|\\d+[.)])\\s+")
