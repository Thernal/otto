package io.thernal.otto.features.otto.impl.presentation.view.otto.file

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import io.thernal.otto.core.designsystem.components.button.size.small
import io.thernal.otto.core.designsystem.components.ot.OtAppBar
import io.thernal.otto.core.designsystem.foundation.ot.OtSpace
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.features.otto.impl.presentation.view.otto.file.components.OttoFileRow
import io.thernal.otto.features.otto.impl.presentation.view.otto.file.contract.OttoFilesIntent
import io.thernal.otto.features.otto.impl.presentation.view.otto.file.contract.OttoFilesState
import org.jetbrains.compose.resources.stringResource
import otto.features.otto.impl.generated.resources.Res
import otto.features.otto.impl.generated.resources.otto_files
import otto.features.otto.impl.generated.resources.otto_files_empty

@Composable
internal fun OttoFilesContent(
    state: State<OttoFilesState>,
    onIntent: (OttoFilesIntent) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize().background(OtTheme.colors.background02)) {
        OtAppBar(title = stringResource(Res.string.otto_files), onBack = onBack)
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = WindowInsets.navigationBars.asPaddingValues(),
        ) {
            val screen = state.value
            if (screen.isLoaded && screen.files.isEmpty()) {
                item(key = "empty") {
                    BasicText(
                        text = stringResource(Res.string.otto_files_empty),
                        modifier = Modifier.padding(OtSpace.s16),
                        style = OtTheme.type.small.copy(color = OtTheme.colors.content04),
                    )
                }
            }
            items(items = screen.files, key = { file -> file.fileId }) { file ->
                OttoFileRow(
                    file = file,
                    phase = screen.phaseOf(file.fileId),
                    onOpen = { onIntent(OttoFilesIntent.Open(file = file)) },
                )
            }
        }
    }
}

@DsPreview
@Composable
private fun Preview() {
    OttoFilesContent(state = rememberUpdatedState(OttoFilesState(isLoaded = true)), onIntent = {}, onBack = {})
}
