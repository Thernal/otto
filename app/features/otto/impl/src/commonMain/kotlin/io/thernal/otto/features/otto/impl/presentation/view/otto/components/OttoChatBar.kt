package io.thernal.otto.features.otto.impl.presentation.view.otto.components

import otto.features.otto.impl.generated.resources.Res
import otto.features.otto.impl.generated.resources.otto_chat_offline
import otto.features.otto.impl.generated.resources.otto_choose_manager
import otto.features.otto.impl.generated.resources.otto_name
import otto.features.otto.impl.generated.resources.otto_others_waiting
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import io.thernal.otto.core.designsystem.components.ot.OtAppBar
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.features.otto.impl.presentation.view.otto.mapper.label
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoMacItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoPhase
import org.jetbrains.compose.resources.stringResource

/**
 * The manager chat's head: Otto's state and the computer it runs on ([mac] `null` until known); [hasBack] where the
 * chat is not the app's first screen. [canChoose] while more than one computer runs an Otto; [others] is how many
 * chats wait on the owner at the other managers.
 */
internal data class OttoChatBarState(
    val phase: OttoPhase,
    val mac: OttoMacItem?,
    val hasBack: Boolean,
    val canChoose: Boolean = false,
    val others: Int = 0,
)

@Immutable
internal data class OttoChatBarCallbacks(
    val onBack: () -> Unit,
    val onRenew: () -> Unit,
    val menu: OttoMenuCallbacks,
    val onChoose: () -> Unit = {},
)

/**
 * The design's head, "Otto" alone, then the menu (search, a new session, Stop). Between them only what is worth saying:
 * which computer, when there is more than one to choose from — a tap opens the managers, and it counts what waits at
 * the others —, that it is offline, or that Otto does not run there.
 */
@Composable
internal fun OttoChatBar(
    state: State<OttoChatBarState>,
    callbacks: OttoChatBarCallbacks,
    modifier: Modifier = Modifier,
) {
    val bar = state.value
    val mac = bar.mac
    val phase = stringResource(bar.phase.label())
    val news = when {
        mac == null -> null
        !mac.isOnline -> stringResource(Res.string.otto_chat_offline, mac.age)
        bar.phase in QUIET_PHASES -> phase
        else -> null
    }
    val computer = mac?.name?.takeIf { bar.canChoose }

    OtAppBar(
        title = stringResource(Res.string.otto_name),
        modifier = modifier,
        onBack = callbacks.onBack.takeIf { bar.hasBack },
    ) {
        OttoChatWhere(
            text = listOfNotNull(computer, news).joinToString(SEPARATOR),
            onChoose = callbacks.onChoose.takeIf { bar.canChoose },
            chooseLabel = stringResource(Res.string.otto_choose_manager, mac?.name ?: phase),
            others = bar.others,
            othersDescription = stringResource(Res.string.otto_others_waiting, bar.others),
        )
        OttoMenu(
            isStopEnabled = bar.phase == OttoPhase.Working || bar.phase == OttoPhase.Waiting,
            onRenew = callbacks.onRenew,
            callbacks = callbacks.menu,
        )
    }
}

private const val SEPARATOR = " · "

/** Otto is not answering: its state is said beside the computer's name. */
private val QUIET_PHASES = setOf(OttoPhase.Offline, OttoPhase.Starting, OttoPhase.Stopped)

@DsPreview
@Composable
private fun Preview() {
    OttoChatBar(
        state = rememberUpdatedState(
            OttoChatBarState(
                phase = OttoPhase.Working,
                mac = OttoMacItem(name = "Quiet Heron", isOnline = false, age = "14m"),
                hasBack = false,
            ),
        ),
        callbacks = OttoChatBarCallbacks(
            onBack = {},
            onRenew = {},
            menu = OttoMenuCallbacks(onSearch = {}, onStop = {}),
        ),
    )
}
