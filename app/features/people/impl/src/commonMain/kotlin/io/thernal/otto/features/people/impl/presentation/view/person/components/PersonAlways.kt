package io.thernal.otto.features.people.impl.presentation.view.person.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import io.thernal.otto.core.designsystem.components.ot.OtButton
import io.thernal.otto.core.designsystem.components.ot.OtEmphasis
import io.thernal.otto.core.designsystem.components.ot.OtHeading
import io.thernal.otto.core.designsystem.components.ot.OtText
import io.thernal.otto.core.designsystem.foundation.ot.OtSpace
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import org.jetbrains.compose.resources.stringResource
import otto.features.people.impl.generated.resources.Res
import otto.features.people.impl.generated.resources.people_always_allowed
import otto.features.people.impl.generated.resources.people_stop

/** The commands that run without asking, each stopped by its own key. */
@Composable
internal fun PersonAlways(
    commands: ImmutableList<String>,
    onStop: (command: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        OtHeading(
            text = stringResource(Res.string.people_always_allowed),
            modifier = Modifier.padding(horizontal = OtSpace.s8),
        )
        commands.forEach { command ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = OtSpace.s8),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OtText(
                    text = command,
                    style = OtTheme.type.code.copy(color = OtTheme.colors.content01),
                    modifier = Modifier.weight(1f),
                )
                OtButton(
                    label = stringResource(Res.string.people_stop),
                    onClick = { onStop(command) },
                    emphasis = OtEmphasis.Ghost,
                )
            }
        }
    }
}

@DsPreview
@Composable
private fun Preview() {
    PersonAlways(commands = persistentListOf("build-shopfront", "test-shopfront"), onStop = {})
}
