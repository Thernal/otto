package io.thernal.otto.features.otto.impl.presentation.view.otto.components

import io.thernal.otto.features.otto.impl.presentation.view.otto.action.model.OttoActionItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.action.model.OttoActionPhase
import otto.features.otto.impl.generated.resources.Res
import otto.features.otto.impl.generated.resources.otto_action_state_declined
import otto.features.otto.impl.generated.resources.otto_action_state_done
import otto.features.otto.impl.generated.resources.otto_action_state_expired
import otto.features.otto.impl.generated.resources.otto_action_state_failed
import otto.features.otto.impl.generated.resources.otto_action_state_failed_no_exit
import otto.features.otto.impl.generated.resources.otto_action_state_running
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import com.composables.icons.lucide.Hourglass
import com.composables.icons.lucide.Lucide
import io.thernal.otto.core.designsystem.foundation.format.age
import kotlinx.datetime.TimeZone
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Instant

/**
 * Where the card stands in a few words: the time an open one has left (it wears [statusIcon]), how a finished one
 * ended.
 */
@Composable
internal fun OttoActionItem.statusLabel(): String {
    val exitCode = exitCode
    return when (phase) {
        OttoActionPhase.Open -> minutesLeft.asAge()

        OttoActionPhase.Running -> stringResource(Res.string.otto_action_state_running)

        OttoActionPhase.Done -> stringResource(Res.string.otto_action_state_done, exitCode ?: 0)

        OttoActionPhase.Failed -> if (exitCode != null) {
            stringResource(Res.string.otto_action_state_failed, exitCode)
        } else {
            stringResource(Res.string.otto_action_state_failed_no_exit)
        }

        OttoActionPhase.Declined -> stringResource(Res.string.otto_action_state_declined)

        OttoActionPhase.Expired -> stringResource(Res.string.otto_action_state_expired)
    }
}

/** The hourglass a countdown wears (rule 11): an open card's time is what it has left. */
internal fun OttoActionItem.statusIcon(): ImageVector? {
    return Lucide.Hourglass.takeIf { phase == OttoActionPhase.Open }
}

/** The time left in the one format ("28m", "3h"): a card's time is minutes to hours, so no date is ever reached. */
private fun Int.asAge(): String {
    val start = Instant.fromEpochSeconds(0)
    return age(at = start, now = Instant.fromEpochSeconds(toLong() * SECONDS_PER_MINUTE), timeZone = TimeZone.UTC)
}

private const val SECONDS_PER_MINUTE = 60
