package io.thernal.otto.features.otto.impl.presentation.view.otto.components

import otto.features.otto.impl.generated.resources.otto_worker_name
import com.composables.icons.lucide.Wrench
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.runtime.remember
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoMessageKind
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoSearchItem
import otto.features.otto.impl.generated.resources.Res
import otto.features.otto.impl.generated.resources.otto_name
import otto.features.otto.impl.generated.resources.otto_search_empty_text
import otto.features.otto.impl.generated.resources.otto_search_empty_title
import otto.features.otto.impl.generated.resources.otto_you
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import com.composables.icons.lucide.Bot
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Search
import com.composables.icons.lucide.User
import com.composables.icons.lucide.Zap
import io.thernal.otto.core.designsystem.components.emptystate.DsEmptyState
import io.thernal.otto.core.designsystem.components.listrow.DsListRow
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import org.jetbrains.compose.resources.stringResource

/** [query]: the words searched for, marked in each result. */
internal data class OttoSearchResultsState(
    val results: ImmutableList<OttoSearchItem>,
    val isNothingFound: Boolean,
    val query: String = "",
)

/** The messages found, newest first: who wrote it, the words in what is around them. */
@Composable
internal fun OttoSearchResults(
    state: State<OttoSearchResultsState>,
    onResult: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val search = state.value
    val space = DsTheme.space
    val colors = DsTheme.colors

    if (search.isNothingFound) {
        DsEmptyState(
            icon = Lucide.Search,
            title = stringResource(Res.string.otto_search_empty_title),
            text = stringResource(Res.string.otto_search_empty_text),
            modifier = modifier.padding(horizontal = space.gutter, vertical = space.space12),
        )
        return
    }
    val otto = stringResource(Res.string.otto_name)
    val words = remember(search.query) {
        search.query.trim().split(' ').filter { word -> word.isNotBlank() }
    }
    val marked = SpanStyle(fontWeight = DsTheme.typography.weights.bold, color = colors.content01)
    val you = stringResource(Res.string.otto_you)
    val worker = stringResource(Res.string.otto_worker_name)
    LazyColumn(modifier = modifier, contentPadding = PaddingValues(vertical = space.space8)) {
        items(items = search.results, key = { result -> result.id }) { result ->
            val who = when (result.kind) {
                OttoMessageKind.Owner -> you
                OttoMessageKind.Otto, OttoMessageKind.Event -> otto
                OttoMessageKind.Worker -> worker
            }
            DsListRow(
                title = who,
                text = result.text.marked(words = words, style = marked),
                leadIcon = when (result.kind) {
                    OttoMessageKind.Owner -> Lucide.User
                    OttoMessageKind.Otto -> Lucide.Bot
                    OttoMessageKind.Event -> Lucide.Zap
                    OttoMessageKind.Worker -> Lucide.Wrench
                },
                end = result.time,
                onClick = { onResult(result.id) },
            )
        }
    }
}

/** The text with each of [words] in it set in [style], whatever its case. */
private fun String.marked(
    words: List<String>,
    style: SpanStyle,
): AnnotatedString {
    return buildAnnotatedString {
        append(this@marked)
        words.forEach { word ->
            var at = this@marked.indexOf(string = word, ignoreCase = true)
            while (at >= 0) {
                addStyle(style = style, start = at, end = at + word.length)
                at = this@marked.indexOf(string = word, startIndex = at + word.length, ignoreCase = true)
            }
        }
    }
}

@DsPreview
@Composable
private fun Preview() {
    OttoSearchResults(
        state = rememberUpdatedState(
            OttoSearchResultsState(
                results = persistentListOf(
                    OttoSearchItem(
                        id = "1",
                        kind = OttoMessageKind.Otto,
                        text = "…the emulator was leased and the build installed.",
                        time = "12.11 09:13",
                    ),
                ),
                isNothingFound = false,
            ),
        ),
        onResult = {},
    )
}
