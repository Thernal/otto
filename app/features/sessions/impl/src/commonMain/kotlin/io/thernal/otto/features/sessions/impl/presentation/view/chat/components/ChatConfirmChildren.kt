package io.thernal.otto.features.sessions.impl.presentation.view.chat.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import otto.features.sessions.impl.generated.resources.Res
import otto.features.sessions.impl.generated.resources.chat_children_close
import otto.features.sessions.impl.generated.resources.chat_children_close_text
import otto.features.sessions.impl.generated.resources.chat_children_keep
import otto.features.sessions.impl.generated.resources.chat_children_keep_text
import otto.features.sessions.impl.generated.resources.chat_children_title
import io.thernal.otto.core.designsystem.components.choices.DsChoice
import io.thernal.otto.core.designsystem.components.choices.DsRadioRows
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import kotlinx.collections.immutable.persistentListOf
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** What closing does to the agents it started: they keep running, or close too — all those under it. */
@Composable
internal fun ChatConfirmChildren(
    state: ChatConfirmSheetState,
    onChildren: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val title = pluralStringResource(Res.plurals.chat_children_title, state.childCount, state.childCount)

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(DsTheme.space.space4),
    ) {
        DsText(text = title, style = DsTheme.typography.label)
        DsRadioRows(
            description = title,
            choices = persistentListOf(
                DsChoice(
                    text = stringResource(Res.string.chat_children_keep),
                    detail = stringResource(Res.string.chat_children_keep_text),
                ),
                DsChoice(
                    text = stringResource(Res.string.chat_children_close),
                    detail = pluralStringResource(
                        Res.plurals.chat_children_close_text,
                        state.descendantCount,
                        state.descendantCount,
                    ),
                ),
            ),
            selected = if (state.isClosingChildren) {
                1
            } else {
                0
            },
            onSelect = { index -> onChildren(index == 1) },
        )
    }
}
