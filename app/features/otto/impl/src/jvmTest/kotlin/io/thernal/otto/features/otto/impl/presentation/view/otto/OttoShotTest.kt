package io.thernal.otto.features.otto.impl.presentation.view.otto

import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.persistentSetOf
import io.thernal.otto.features.otto.impl.presentation.view.otto.file.model.OttoFilePhase
import io.thernal.otto.features.otto.impl.presentation.view.otto.file.model.OttoFileKind
import io.thernal.otto.features.otto.impl.presentation.view.otto.file.model.OttoFileItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.file.contract.OttoFilesState
import io.thernal.otto.features.otto.impl.presentation.view.otto.file.OttoFilesContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import io.thernal.otto.core.designsystem.testing.PhoneShots
import io.thernal.otto.features.otto.impl.presentation.view.otto.contract.OttoCallbacks
import io.thernal.otto.features.otto.impl.presentation.view.otto.contract.OttoState
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoMacItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoManagerItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoPhase
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoPlace
import kotlin.test.Test
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList

/** Otto's page without a terminal to show, and its files, as a phone draws them; see [PhoneShots]. */
class OttoShotTest {
    private val shots = PhoneShots()

    @Test
    fun `Otto's page`() {
        shots.shoot("otto-window-starting") {
            Page(OttoState(place = OttoPlace.Terminal(macId = "m", sessionId = null), phase = OttoPhase.Starting))
        }
        shots.shoot("otto-window-none") { Page(OttoState(place = OttoPlace.Nowhere, phase = OttoPhase.Idle)) }
        shots.shoot("otto-window-offline") {
            Page(OttoState(place = OttoPlace.Nowhere, mac = Mac, managers = Managers))
        }
    }

    @Test
    fun `the files`() {
        shots.shoot("otto-files") {
            OttoFilesContent(
                state = rememberUpdatedState(
                    OttoFilesState(
                        isLoaded = true,
                        files = persistentListOf(
                            file("report.md", OttoFileKind.Markdown, "What the tests found"),
                            file("screen.png", OttoFileKind.Image, null),
                            file("build.log", OttoFileKind.Text, "The failing build, whole"),
                            file("contract.pdf", OttoFileKind.Pdf, null),
                        ),
                        saved = persistentSetOf("screen.png", "contract.pdf"),
                        progress = persistentMapOf("build.log" to OttoFilePhase.Downloading(progress = 0.4f)),
                    ),
                ),
                onIntent = {},
                onBack = {},
            )
        }
    }
}

@Composable
private fun Page(state: OttoState) {
    OttoContent(
        state = rememberUpdatedState(state),
        hasBack = false,
        onIntent = {},
        callbacks = OttoCallbacks(onBack = {}, onFiles = {}),
    )
}

private fun file(
    name: String,
    kind: OttoFileKind,
    title: String?,
): OttoFileItem {
    return OttoFileItem(
        fileId = name,
        name = name,
        mime = "",
        size = "12 KB",
        kind = kind,
        title = title,
        path = null,
    )
}

private val Mac = OttoMacItem(name = "Quiet Heron", isOnline = false, age = "14m")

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
