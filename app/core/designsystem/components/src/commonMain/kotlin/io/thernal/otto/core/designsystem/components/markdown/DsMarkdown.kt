package io.thernal.otto.core.designsystem.components.markdown

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Copy
import com.composables.icons.lucide.Lucide
import com.mikepenz.markdown.compose.Markdown
import com.mikepenz.markdown.compose.components.markdownComponents
import com.mikepenz.markdown.compose.elements.MarkdownCodeBlock
import com.mikepenz.markdown.compose.elements.MarkdownCodeFence
import com.mikepenz.markdown.model.DefaultMarkdownColors
import com.mikepenz.markdown.model.DefaultMarkdownTypography
import com.mikepenz.markdown.model.markdownAnnotator
import com.mikepenz.markdown.model.markdownDimens
import com.mikepenz.markdown.model.markdownPadding
import io.thernal.otto.core.designsystem.components.text.LocalContentColor
import io.thernal.otto.core.designsystem.components.text.LocalTextStyle
import io.thernal.otto.core.designsystem.foundation.color.account
import io.thernal.otto.core.designsystem.foundation.theme.DsPastel
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import org.intellij.markdown.MarkdownElementTypes
import org.intellij.markdown.ast.getTextInNode

/**
 * Markdown as Claude writes it — headings, emphasis, inline code, code blocks, lists, quotes, links, tables — in the
 * container's colour and style unless given, like [io.thernal.otto.core.designsystem.components.text.DsText].
 * Parsed as it is composed, not in the background: a message in a scrolled list has its height at once.
 *
 * The text is selectable: a long press picks a word, the handles widen it, the system's menu copies it; a link still
 * opens on a tap. With [copy], every code block has a key that copies the whole block.
 *
 * [isInBubble] is for a line of the chat: nothing before the first block nor after the last, ten between two
 * paragraphs, and inline code a plain 13 sp mono that reads as part of the sentence, with no chip behind it.
 */
@Composable
fun DsMarkdown(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle? = null,
    color: Color = Color.Unspecified,
    copy: DsCodeCopy? = null,
    isInBubble: Boolean = false,
) {
    val colors = DsTheme.colors
    val typography = DsTheme.typography
    val space = DsTheme.space
    val content = color
        .takeOrElse { LocalContentColor.current }
        .takeOrElse { colors.content01 }
    val paragraph = (style ?: LocalTextStyle.current ?: typography.body).merge(color = content)
    val bold = paragraph.copy(fontWeight = typography.weights.bold)
    val code = typography.code.merge(color = content)
    // The renderer puts one gap before the first block and three between two paragraphs (the blank line's two
    // line-end nodes take a slot each), so a third of the gap wanted makes the ten between and the first is cut.
    val block = if (isInBubble) {
        space.space10 / BLOCK_SLOTS
    } else {
        space.space10
    }
    val inlineCode = if (isInBubble) {
        typography.codeInline.copy(
            fontSize = INLINE_CODE_BUBBLE.sp,
        )
    } else {
        typography.codeInline
    }
    val inlineCodeBackground = if (isInBubble) {
        Color.Transparent
    } else {
        colors.background03
    }
    // The renderer pads a code span with a space on each side, for its chip; in a bubble there is no chip, so the
    // code is the sentence's own text and "/v1/orders." stays one word.
    val annotator = if (isInBubble) {
        val span = paragraph.merge(inlineCode).toSpanStyle()
        markdownAnnotator { source, node ->
            if (node.type != MarkdownElementTypes.CODE_SPAN) {
                return@markdownAnnotator false
            }
            withStyle(span) {
                append(node.children.drop(1).dropLast(1).joinToString(separator = "") { it.getTextInNode(source) })
            }
            true
        }
    } else {
        markdownAnnotator()
    }

    SelectionContainer(
        modifier = if (isInBubble) {
            modifier.layout { measurable, constraints ->
                val placeable = measurable.measure(constraints)
                val cut = block.roundToPx().coerceAtMost(placeable.height)
                layout(width = placeable.width, height = placeable.height - cut) { placeable.place(x = 0, y = -cut) }
            }
        } else {
            modifier
        },
    ) {
        Markdown(
            content = text,
            colors = DefaultMarkdownColors(
                text = content,
                codeBackground = colors.background03,
                inlineCodeBackground = inlineCodeBackground,
                dividerColor = colors.border01,
                tableBackground = colors.background03,
            ),
            typography = DefaultMarkdownTypography(
                h1 = typography.bodyLg.merge(color = content, fontWeight = typography.weights.heavy),
                h2 = typography.bodyLg.merge(color = content, fontWeight = typography.weights.bold),
                h3 = bold,
                h4 = bold,
                h5 = bold,
                h6 = bold,
                text = paragraph,
                code = code,
                inlineCode = paragraph.merge(inlineCode),
                quote = paragraph.merge(color = colors.content02),
                paragraph = paragraph,
                ordered = paragraph,
                bullet = paragraph,
                list = paragraph,
                textLink = TextLinkStyles(style = SpanStyle(textDecoration = TextDecoration.Underline)),
                table = paragraph,
            ),
            // Markdown fills the size it is given unless told otherwise; the container takes the caller's modifier.
            modifier = Modifier,
            padding = markdownPadding(
                block = block,
                list = space.space4,
                listItemTop = space.space2,
                listItemBottom = space.space2,
                listIndent = space.space8,
            ),
            dimens = markdownDimens(
                dividerThickness = DsTheme.borderWidth.hairline,
                blockQuoteThickness = DsTheme.borderWidth.strong,
                tableCellPadding = space.space8,
            ),
            components = markdownComponents(
                codeFence = { model ->
                    MarkdownCodeFence(content = model.content, node = model.node, style = code) { block, _, _ ->
                        CodeWell(code = block, style = code, copy = copy)
                    }
                },
                codeBlock = { model ->
                    MarkdownCodeBlock(content = model.content, node = model.node, style = code) { block, _, _ ->
                        CodeWell(code = block, style = code, copy = copy)
                    }
                },
            ),
            annotator = annotator,
            immediate = true,
        )
    }
}

private const val BLOCK_SLOTS = 3
private const val INLINE_CODE_BUBBLE = 13

private const val PREVIEW = """## Phase 6b shipped

The rules are **deployed** and `otto install` ran in *all three* aliases:

1. docs `ea51fc6`
2. cli `a76e2eb`, `f6d82b7`
   - rules: 61 cases
   - daemon: 132 cases

| Repo | Tests |
|---|---|
| cli | 23 passed |
| mobile | green |

```sh
./gradlew :core:protocol:allTests
```

```kotlin
@SerialName("multiSelect")
val isMultiSelect: Boolean = false,
```

> The work Mac still needs `otto install` — see [the README](https://github.com/Thernal).
"""

private val PreviewCopy = DsCodeCopy(icon = Lucide.Copy, doneIcon = Lucide.Check, label = "Copy code")

@DsPreview
@Composable
private fun Preview() {
    DsMarkdown(text = PREVIEW, copy = PreviewCopy)
}

@DsPreview
@Composable
private fun PastelPreview() {
    Box(modifier = Modifier.background(DsTheme.colors.account(1)).padding(DsTheme.space.space16)) {
        DsPastel {
            DsMarkdown(text = PREVIEW, style = DsTheme.typography.label)
        }
    }
}
