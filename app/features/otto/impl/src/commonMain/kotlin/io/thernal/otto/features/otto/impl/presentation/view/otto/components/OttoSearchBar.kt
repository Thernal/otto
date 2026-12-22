package io.thernal.otto.features.otto.impl.presentation.view.otto.components

import androidx.navigationevent.compose.rememberNavigationEventState
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.NavigationEventInfo
import androidx.compose.ui.platform.LocalInspectionMode
import com.composables.icons.lucide.X
import otto.features.otto.impl.generated.resources.otto_search_clear
import otto.features.otto.impl.generated.resources.Res
import otto.features.otto.impl.generated.resources.otto_search_close
import otto.features.otto.impl.generated.resources.otto_search_placeholder
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import com.composables.icons.lucide.ArrowLeft
import com.composables.icons.lucide.Lucide
import io.thernal.otto.core.designsystem.components.appbar.DsAppBar
import io.thernal.otto.core.designsystem.components.button.DsButtonEmphasis
import io.thernal.otto.core.designsystem.components.button.DsButtonSize
import io.thernal.otto.core.designsystem.components.button.DsIconButton
import io.thernal.otto.core.designsystem.components.button.emphasis.quiet
import io.thernal.otto.core.designsystem.components.button.size.small
import io.thernal.otto.core.designsystem.components.field.DsTextField
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import org.jetbrains.compose.resources.stringResource

@Immutable
internal data class OttoSearchBarCallbacks(
    val onQuery: (String) -> Unit,
    val onClose: () -> Unit,
)

/**
 * In place of the header while the chat is searched; the field takes the keyboard as it opens, and a key inside it
 * clears what is typed. Back — the key, the gesture — closes the search, not the screen.
 */
@Composable
internal fun OttoSearchBar(
    query: State<String>,
    callbacks: OttoSearchBarCallbacks,
    modifier: Modifier = Modifier,
) {
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(focusRequester) { focusRequester.requestFocus() }
    if (!LocalInspectionMode.current) {
        NavigationBackHandler(
            state = rememberNavigationEventState(currentInfo = NavigationEventInfo.None),
            onBackCompleted = callbacks.onClose,
        )
    }

    DsAppBar(
        modifier = modifier,
        navigation = {
            DsIconButton(
                icon = Lucide.ArrowLeft,
                contentDescription = stringResource(Res.string.otto_search_close),
                onClick = callbacks.onClose,
                emphasis = DsButtonEmphasis.quiet,
                size = DsButtonSize.small,
            )
        },
    ) {
        DsTextField(
            text = query,
            onChange = callbacks.onQuery,
            modifier = Modifier
                .weight(1f)
                .padding(start = DsTheme.space.space8)
                .focusRequester(focusRequester),
            placeholder = stringResource(Res.string.otto_search_placeholder),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            trailing = if (query.value.isNotEmpty()) {
                {
                    DsIconButton(
                        icon = Lucide.X,
                        contentDescription = stringResource(Res.string.otto_search_clear),
                        onClick = { callbacks.onQuery("") },
                        emphasis = DsButtonEmphasis.quiet,
                        size = DsButtonSize.small,
                    )
                }
            } else {
                null
            },
        )
    }
}

@DsPreview
@Composable
private fun Preview() {
    OttoSearchBar(
        query = rememberUpdatedState("emulator"),
        callbacks = OttoSearchBarCallbacks(onQuery = {}, onClose = {}),
    )
}
