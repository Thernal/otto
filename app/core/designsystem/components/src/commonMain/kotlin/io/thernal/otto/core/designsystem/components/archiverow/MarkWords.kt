package io.thernal.otto.core.designsystem.components.archiverow

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString

/** [text] with every place one of [words] stands, in any case, drawn in [style]. */
fun markWords(
    text: String,
    words: List<String>,
    style: SpanStyle,
): AnnotatedString {
    return buildAnnotatedString {
        append(text)
        words.filter { it.isNotBlank() }.forEach { word ->
            var at = text.indexOf(string = word, ignoreCase = true)
            while (at >= 0) {
                addStyle(style = style, start = at, end = at + word.length)
                at = text.indexOf(string = word, startIndex = at + word.length, ignoreCase = true)
            }
        }
    }
}
