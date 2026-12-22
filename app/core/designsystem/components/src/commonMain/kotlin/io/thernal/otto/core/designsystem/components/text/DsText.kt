package io.thernal.otto.core.designsystem.components.text

import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/**
 * Text in the container's colour and style ([LocalContentColor], [LocalTextStyle]) unless given. [autoSize] shrinks a poster line to fit the width instead of wrapping it.
 * [onTextLayout] tells, among the rest, whether [maxLines] cut it.
 */
@Composable
fun DsText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle? = null,
    color: Color = Color.Unspecified,
    textAlign: TextAlign = TextAlign.Unspecified,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    autoSize: TextAutoSize? = null,
    onTextLayout: ((TextLayoutResult) -> Unit)? = null,
) {
    BasicText(
        text = text,
        modifier = modifier,
        style = resolveStyle(style = style, color = color, textAlign = textAlign),
        onTextLayout = onTextLayout,
        overflow = overflow,
        maxLines = maxLines,
        autoSize = autoSize,
    )
}

/** [DsText] with spans of its own: a command in [DsTheme.typography]'s `codeInline`, a bold word. */
@Composable
fun DsText(
    text: AnnotatedString,
    modifier: Modifier = Modifier,
    style: TextStyle? = null,
    color: Color = Color.Unspecified,
    textAlign: TextAlign = TextAlign.Unspecified,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
) {
    BasicText(
        text = text,
        modifier = modifier,
        style = resolveStyle(style = style, color = color, textAlign = textAlign),
        overflow = overflow,
        maxLines = maxLines,
    )
}

@Composable
private fun resolveStyle(
    style: TextStyle?,
    color: Color,
    textAlign: TextAlign,
): TextStyle {
    val resolvedStyle = style ?: LocalTextStyle.current ?: DsTheme.typography.body
    val resolvedColor = color
        .takeOrElse { LocalContentColor.current }
        .takeOrElse { DsTheme.colors.content01 }
    return resolvedStyle.merge(color = resolvedColor, textAlign = textAlign)
}

@DsPreview
@Composable
private fun Preview() {
    Column {
        DsText(text = "Otto", style = DsTheme.typography.headline)
        DsText(text = "Your Mac's Claude Code sessions, dealt to your phone one at a time.")
        DsText(text = "./gradlew build", style = DsTheme.typography.code, color = DsTheme.colors.content03)
        DsText(
            text = buildAnnotatedString {
                append("On the Mac, run ")
                withStyle(DsTheme.typography.codeInline) { append("otto pair") }
                append(".")
            },
        )
    }
}
