package io.thernal.otto.features.otto.impl.presentation.view.viewer.components

import otto.features.otto.impl.generated.resources.Res
import otto.features.otto.impl.generated.resources.otto_file_cut
import otto.features.otto.impl.generated.resources.otto_file_missing_text
import otto.features.otto.impl.generated.resources.otto_file_missing_title
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.Modifier
import com.composables.icons.lucide.File
import com.composables.icons.lucide.Lucide
import io.thernal.otto.core.designsystem.components.emptystate.DsEmptyState
import io.thernal.otto.core.designsystem.components.markdown.DsMarkdown
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import io.thernal.otto.features.otto.impl.presentation.view.viewer.preview.OttoViewerBodyStatePreviewProvider
import org.jetbrains.compose.resources.stringResource

/** [text] as read; [isMissing] when this phone has no copy; [isCut] when the file goes on past what was read. */
@Immutable
internal data class OttoViewerBodyState(
    val text: String,
    val isMarkdown: Boolean,
    val isMissing: Boolean,
    val isCut: Boolean,
)

/**
 * The file as it reads: markdown rendered, anything else as the plain text it is, in the mono face, selectable. A link
 * in it opens in the browser on a tap, and that is all: nothing in the file is run.
 */
@Composable
internal fun OttoViewerBody(
    state: State<OttoViewerBodyState>,
    modifier: Modifier = Modifier,
) {
    val body = state.value
    val space = DsTheme.space

    if (body.isMissing) {
        DsEmptyState(
            icon = Lucide.File,
            title = stringResource(Res.string.otto_file_missing_title),
            text = stringResource(Res.string.otto_file_missing_text),
            modifier = modifier.padding(horizontal = space.gutter, vertical = space.space12),
        )
        return
    }
    if (body.isMarkdown) {
        Column(
            modifier = modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = space.gutter, vertical = space.space12),
        ) {
            SelectionContainer { DsMarkdown(text = body.text) }
            if (body.isCut) {
                Cut()
            }
        }
        return
    }
    val lines = remember(body.text) { body.text.lines() }
    SelectionContainer(modifier = modifier) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = space.gutter, vertical = space.space12),
        ) {
            items(items = lines) { line ->
                // An empty line still takes its height.
                DsText(text = line.ifEmpty { BLANK }, style = DsTheme.typography.code, color = DsTheme.colors.content01)
            }
            if (body.isCut) {
                item { Cut() }
            }
        }
    }
}

@Composable
private fun Cut() {
    DsText(
        text = stringResource(Res.string.otto_file_cut),
        modifier = Modifier.padding(top = DsTheme.space.space12),
        style = DsTheme.typography.caption,
        color = DsTheme.colors.content03,
    )
}

private const val BLANK = " "

@DsPreview
@Composable
private fun Preview(@PreviewParameter(OttoViewerBodyStatePreviewProvider::class) state: OttoViewerBodyState) {
    OttoViewerBody(state = rememberUpdatedState(state))
}
