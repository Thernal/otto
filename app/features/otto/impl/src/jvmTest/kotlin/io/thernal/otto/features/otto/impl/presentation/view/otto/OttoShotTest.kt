package io.thernal.otto.features.otto.impl.presentation.view.otto

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.thernal.otto.core.designsystem.components.ot.OtPlace
import io.thernal.otto.core.designsystem.components.ot.OtTabBar
import io.thernal.otto.core.designsystem.testing.PhoneShots
import io.thernal.otto.features.otto.impl.presentation.view.otto.contract.OttoCallbacks
import io.thernal.otto.features.otto.impl.presentation.view.otto.contract.OttoState
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoMacItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoManagerItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoMessageItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoMessageKind
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoPhase
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoPlace
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoStatus
import kotlin.test.Test
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList

/** The chat with Otto as a phone draws it, for a look beside the design; see [PhoneShots]. */
class OttoShotTest {
    private val shots = PhoneShots()

    @Test
    fun `the chat`() {
        shots.shoot("otto") { Tab(Chat) }
        shots.shoot("otto-window-starting") {
            Tab(Empty.copy(place = OttoPlace.Terminal(macId = "m", sessionId = null), status = Starting))
        }
        shots.shoot("otto-empty") { Tab(Empty) }
        shots.shoot("otto-typing", keyboard = 300) { Tab(Chat.copy(draft = "Biri silinsin, qalanına dəymə.")) }
        shots.shoot("otto-offline") {
            Tab(Chat.copy(mac = Mac.copy(isOnline = false, age = "14m"), managers = Managers))
        }
    }
}

@Composable
private fun Tab(state: OttoState) {
    Column(modifier = Modifier.fillMaxSize()) {
        // As the home's frame: the bar's height, the gestures under it included, is the place's inset already.
        Box(modifier = Modifier.weight(1f).consumeWindowInsets(PaddingValues(bottom = 76.dp))) {
            OttoContent(
                state = rememberUpdatedState(state),
                hasBack = false,
                onIntent = {},
                callbacks = OttoCallbacks(onBack = {}, onPairAgain = {}),
            )
        }
        OtTabBar(
            places = listOf("Otto", "Waiting", "Projects", "Numbers").map { name ->
                OtPlace(label = name, icon = {}, isCurrent = name == "Otto", onClick = {})
            },
        )
    }
}

private val Mac = OttoMacItem(name = "Quiet Heron", isOnline = true, age = "")

private val Managers = listOf("Quiet Heron", "Amber Otter").map { name ->
    OttoManagerItem(
        macId = name,
        computer = name,
        lastLine = null,
        offlineSince = null,
        waiting = 1,
        isCurrent = name == "Quiet Heron",
    )
}.toImmutableList()

private val Empty = OttoState(
    status = OttoStatus(phase = OttoPhase.Idle, context = 12, lastLine = null),
    mac = Mac,
    isLoaded = true,
)

private val Starting = OttoStatus(phase = OttoPhase.Starting, context = null, lastLine = null)

private val Chat = Empty.copy(
    messages = persistentListOf(
        message("1", OttoMessageKind.Owner, "Kestrel üçün buraxılış qeydlərini yaz."),
        message("2", OttoMessageKind.Otto, "İki yığılma gedir, ona görə növbəyə qoydum. Biri bitən kimi başlayacaq."),
        message("3", OttoMessageKind.Event, "Buraxılış qeydləri started on Kestrel mobile"),
        message("4", OttoMessageKind.Owner, "Nə var, nə yox?"),
        message(
            "5",
            OttoMessageKind.Otto,
            "Üç iş səni gözləyir:\n\n- **Arxivdə axtarış**: icazə istəyir\n- **Şərh siyahısı**: sual verir",
        ),
        message("6", OttoMessageKind.Owner, "Köhnə worktree-ləri təmizlə."),
        message("7", OttoMessageKind.Otto, "Biri silinə bilər: 3 GB, branch-i qalır. Silim?").copy(isYesNo = true),
    ),
)

private fun message(
    id: String,
    kind: OttoMessageKind,
    text: String,
): OttoMessageItem {
    return OttoMessageItem(id = id, kind = kind, text = text, time = "09:1$id", source = null, delivery = null)
}
