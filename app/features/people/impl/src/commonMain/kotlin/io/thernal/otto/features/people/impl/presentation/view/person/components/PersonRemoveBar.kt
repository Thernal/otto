package io.thernal.otto.features.people.impl.presentation.view.person.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.thernal.otto.core.designsystem.components.ot.OtAction
import io.thernal.otto.core.designsystem.components.ot.OtActionBar
import io.thernal.otto.core.designsystem.components.ot.OtEmphasis
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import org.jetbrains.compose.resources.stringResource
import otto.features.people.impl.generated.resources.Res
import otto.features.people.impl.generated.resources.people_remove

/** The one key at the foot of a person's page: what it does is not taken back. */
@Composable
internal fun PersonRemoveBar(
    name: String,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OtActionBar(
        actions = listOf(
            OtAction(
                label = stringResource(Res.string.people_remove, name),
                emphasis = OtEmphasis.Secondary,
                onClick = onRemove,
                isDanger = true,
            ),
        ),
        modifier = modifier.background(OtTheme.colors.background01).navigationBarsPadding(),
    )
}

@DsPreview
@Composable
private fun Preview() {
    PersonRemoveBar(name = "Mira", onRemove = {})
}
