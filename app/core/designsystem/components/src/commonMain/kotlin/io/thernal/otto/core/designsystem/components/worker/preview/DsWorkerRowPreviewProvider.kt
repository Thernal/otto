package io.thernal.otto.core.designsystem.components.worker.preview

import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import io.thernal.otto.core.designsystem.components.density.DsDensity
import io.thernal.otto.core.designsystem.components.state.DsState

internal class DsWorkerRowPreviewProvider : PreviewParameterProvider<DsWorkerRowPreview> {
    override val values: Sequence<DsWorkerRowPreview> = sequenceOf(
        DsWorkerRowPreview(
            state = DsState.Needs,
            task = "Shopfront",
            huePlace = 0,
            title = "Regress test of 2.4",
            line = "waits: adb install -r app-dev-debug.apk",
            account = "work",
            age = "16m",
        ),
        DsWorkerRowPreview(
            state = DsState.Working,
            task = "Otto app",
            huePlace = 3,
            title = "Inbox screen — list and tests",
            line = "./gradlew :features:inbox:impl:test",
            account = "personal",
            age = "now",
        ),
        DsWorkerRowPreview(
            state = DsState.Failed,
            task = "Tester build",
            huePlace = 4,
            title = "Upload the tester build",
            line = "upload refused: the signing key is missing",
            account = "work",
            age = "2h",
        ),
        DsWorkerRowPreview(
            state = DsState.Working,
            task = "Shopfront — release candidate 2.4.0-rc.3 for the internal track",
            huePlace = 0,
            title = "Regress test of the 2.4.0 release candidate on the leased emulator, every flow",
            line = "waits: adb install -r app-dev-debug.apk --continue --stacktrace --info --scan " +
                "-Pandroid.testInstrumentationRunnerArguments.class=io.shopfront.RegressSuite",
            account = "freelance-clients-2026",
            age = "12d",
        ),
        DsWorkerRowPreview(
            state = DsState.Working,
            task = "Spares",
            huePlace = 2,
            title = "API v2 migration",
            line = "Edit src/api/orders.ts",
            account = "freelance",
            age = "1m",
            density = DsDensity.Desk,
            contextFraction = 0.61f,
        ),
        DsWorkerRowPreview(
            state = DsState.Failed,
            task = "Shopfront — release candidate 2.4.0-rc.3 for the internal track",
            huePlace = 0,
            title = "Inbox screen — the list, its filters, the read state and the tests for each",
            line = "upload refused: the signing key is missing --continue --stacktrace --info --scan",
            account = "freelance-clients-2026",
            age = "23h",
            density = DsDensity.Desk,
            contextFraction = 0.18f,
        ),
    )
}
