package io.thernal.otto.features.sessions.impl.presentation.view.archive.preview

import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import io.thernal.otto.core.designsystem.components.archiverow.DsArchiveEntry
import io.thernal.otto.core.designsystem.components.state.DsState
import io.thernal.otto.features.sessions.api.domain.model.ArchivedAgent
import io.thernal.otto.features.sessions.impl.presentation.view.archive.contract.ArchiveState
import io.thernal.otto.features.sessions.impl.presentation.view.archive.model.ArchiveDay
import io.thernal.otto.features.sessions.impl.presentation.view.archive.model.ArchiveRowItem
import kotlinx.collections.immutable.persistentListOf

internal class ArchiveStatePreviewProvider : PreviewParameterProvider<ArchiveState> {
    private val day = ArchiveDay(
        label = "Today",
        rows = persistentListOf(
            ArchiveRowItem(
                key = "m/s1",
                agent = ArchivedAgent(
                    macId = "m",
                    sessionId = "s1",
                    name = "Push routes",
                    repo = null,
                    branch = "feat/push-route",
                    model = "Sonnet 5.5",
                    openedAt = null,
                    closedAt = null,
                    tookMillis = null,
                    state = null,
                    result = null,
                    checked = null,
                ),
                entry = DsArchiveEntry(
                    name = "Push routes",
                    where = "Otto · mac · feat/push-route",
                    time = "11:40",
                    state = DsState.Done,
                    stateDescription = "Done",
                    result = "Every push carries a route; the old deep link keeps working.",
                    model = "S",
                    modelDescription = "Sonnet",
                ),
            ),
        ),
    )

    override val values = sequenceOf(
        ArchiveState(days = persistentListOf(day), count = 41, isLoaded = true),
        ArchiveState(
            query = "deep link",
            days = persistentListOf(day),
            marks = persistentListOf("deep", "link"),
            count = 41,
            found = 1,
            unsearched = "Amber Otter",
            isLoaded = true,
        ),
        ArchiveState(query = "zebra", marks = persistentListOf("zebra"), found = 0, isLoaded = true),
        ArchiveState(isLoaded = true),
    )
}
