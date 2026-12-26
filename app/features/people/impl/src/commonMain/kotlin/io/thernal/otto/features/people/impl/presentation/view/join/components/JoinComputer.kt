package io.thernal.otto.features.people.impl.presentation.view.join.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Monitor
import io.thernal.otto.core.designsystem.components.ot.OtGroup
import io.thernal.otto.core.designsystem.components.ot.OtGroupRow
import io.thernal.otto.core.designsystem.components.ot.OtIcon
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.features.sessions.api.domain.model.Mac
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import org.jetbrains.compose.resources.stringResource
import otto.features.people.impl.generated.resources.Res
import otto.features.people.impl.generated.resources.people_which_computer

/** Which of the owner's computers joins, the chosen one marked. */
@Composable
internal fun JoinComputer(
    computers: ImmutableList<Mac>,
    macId: String?,
    onChoose: (macId: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    OtGroup(title = stringResource(Res.string.people_which_computer), modifier = modifier.fillMaxWidth()) {
        computers.forEachIndexed { index, mac ->
            OtGroupRow(
                title = mac.name,
                icon = Lucide.Monitor,
                onClick = { onChoose(mac.id) },
                isFirst = index == 0,
                end = {
                    if (mac.id == macId) {
                        OtIcon(icon = Lucide.Check, tint = OtTheme.colors.interactive01)
                    }
                },
            )
        }
    }
}

@DsPreview
@Composable
private fun Preview() {
    JoinComputer(
        computers = persistentListOf(Mac(id = "m1", name = "Work-Mac", aliases = emptyMap(), lastSeenAt = 0)),
        macId = "m1",
        onChoose = {},
    )
}
