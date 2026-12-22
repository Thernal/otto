package io.thernal.otto.core.designsystem.components.ask.preview

import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import io.thernal.otto.core.designsystem.components.density.DsDensity

internal class DsAskCardPreviewProvider : PreviewParameterProvider<DsAskCardPreview> {
    override val values: Sequence<DsAskCardPreview> = sequenceOf(
        DsAskCardPreview(
            task = "Shopfront",
            huePlace = 0,
            where = "regress-2.4 · Bash",
            age = "16m",
            title = "Install the dev build on the emulator",
            body = "adb -s emulator-5554 install -r app-dev-debug.apk",
            dismiss = "Deny",
            go = "Allow",
            isCode = true,
        ),
        DsAskCardPreview(
            task = "Client",
            huePlace = 1,
            where = "mr-482",
            age = "12m",
            title = "Which test account should the worker use?",
            body = "Both can log in to the staging payments flow; qa-2 has the saved cards.",
            dismiss = "qa-1",
            go = "qa-2",
            isChoice = true,
        ),
        DsAskCardPreview(
            task = "Shopfront",
            huePlace = 0,
            where = "On MacBook Pro",
            age = "28m",
            title = "Tag the Shopfront release",
            body = "Tags the tested release branch’s head with the version you give — the tag CI builds the release " +
                "from.",
            dismiss = "Decline",
            go = "Run…",
            isCountdown = true,
            isBusy = true,
        ),
        DsAskCardPreview(
            task = "Shopfront — release candidate 2.4.0-rc.3 for the internal track",
            huePlace = 0,
            where = "regress-test-of-the-release-candidate · Bash",
            age = "59m",
            title = "Install the dev build of Shopfront 2.4.0-rc.3 on the emulator the regress test leased",
            body = "adb -s emulator-5554 install -r -t -g ~/Projects/Shopfront/app/build/outputs/apk/dev/debug/" +
                "app-dev-debug-2.4.0-rc.3.apk && adb shell am start -n io.shopfront.dev/.MainActivity",
            dismiss = "Deny",
            go = "Allow",
            isCode = true,
        ),
        DsAskCardPreview(
            task = "Shopfront",
            huePlace = 0,
            where = "regress-2.4 · Bash",
            age = "16m",
            title = "Install the dev build on the emulator",
            body = "adb -s emulator-5554 install -r app-dev-debug.apk",
            dismiss = "Deny",
            go = "Allow",
            density = DsDensity.Desk,
            isCode = true,
        ),
    )
}
