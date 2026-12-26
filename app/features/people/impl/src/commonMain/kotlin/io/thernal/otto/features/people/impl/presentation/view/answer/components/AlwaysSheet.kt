package io.thernal.otto.features.people.impl.presentation.view.answer.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntOffset
import io.thernal.otto.core.designsystem.components.ot.OtButton
import io.thernal.otto.core.designsystem.components.ot.OtEmphasis
import io.thernal.otto.core.designsystem.components.ot.OtMenu
import io.thernal.otto.core.designsystem.foundation.ot.OtSpace
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import org.jetbrains.compose.resources.stringResource
import otto.features.people.impl.generated.resources.Res
import otto.features.people.impl.generated.resources.people_always_allow
import otto.features.people.impl.generated.resources.people_always_text
import otto.features.people.impl.generated.resources.people_always_title

/** Asks before a command runs for good: whatever values [person] gives it, the owner is not asked. */
@Composable
internal fun AlwaysSheet(
    person: String,
    command: String,
    onAllow: () -> Unit,
    onDismiss: () -> Unit,
) {
    OtMenu(
        at = IntOffset.Zero,
        onDismiss = onDismiss,
        whose = stringResource(Res.string.people_always_title, command),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = OtSpace.s12).padding(bottom = OtSpace.s12),
            verticalArrangement = Arrangement.spacedBy(OtSpace.s16),
        ) {
            BasicText(
                text = stringResource(Res.string.people_always_text, person),
                style = OtTheme.type.body.copy(color = OtTheme.colors.content01),
            )
            OtButton(
                label = stringResource(Res.string.people_always_allow),
                onClick = onAllow,
                emphasis = OtEmphasis.Primary,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@DsPreview
@Composable
private fun Preview() {
    AlwaysSheet(person = "Mira", command = "build-shopfront", onAllow = {}, onDismiss = {})
}
