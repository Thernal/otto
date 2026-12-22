package io.thernal.otto.features.otto.impl.presentation.view.otto.action.preview

import io.thernal.otto.features.otto.impl.presentation.view.otto.action.model.OttoActionArgItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.action.model.OttoActionInputItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.action.model.OttoActionItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.action.model.OttoActionPhase
import io.thernal.otto.features.otto.impl.presentation.view.otto.action.model.OttoActionRunItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.action.model.OttoActionScriptItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.action.model.OttoActionTrustItem
import kotlinx.collections.immutable.persistentListOf

internal object OttoActionPreviewData {
    val tagRun = OttoActionRunItem(
        program = "/opt/homebrew/bin/git",
        args = persistentListOf(
            OttoActionArgItem(text = "tag", isInput = false),
            OttoActionArgItem(text = "-a", isInput = false),
            OttoActionArgItem(text = "Version", isInput = true),
            OttoActionArgItem(text = "-m", isInput = false),
            OttoActionArgItem(text = "Release notes", isInput = true),
        ),
        cwd = "~/Desktop/Projects/Shopfront",
        script = null,
    )

    val scriptRun = OttoActionRunItem(
        program = "~/.config/otto/scripts/disk-report.sh",
        args = persistentListOf(),
        cwd = "~",
        script = OttoActionScriptItem(
            sha256 = "e8bc8a5ff9cda0db6ca332ba49ad76f5eb7d14be8eb7b328f02a1f026e4fc4e5",
            text = "#!/bin/sh\n# How full the disks are, and the biggest caches.\ndf -h / | sed 1d\n",
        ),
    )

    val inputs = persistentListOf(
        OttoActionInputItem(
            id = "version",
            label = "Version",
            isChoice = false,
            placeholder = "2.4.0",
            options = persistentListOf(),
            limit = 2_000,
        ),
        OttoActionInputItem(
            id = "notes",
            label = "Release notes",
            isChoice = true,
            placeholder = null,
            options = persistentListOf("Fixes", "New features"),
            limit = 2_000,
        ),
    )

    val open = OttoActionItem(
        id = "-a1",
        taskId = "-t1",
        title = "Tag the Shopfront release",
        mac = "MacBook Pro",
        purpose = "The release branch is tested. This tags its head with the version you give — **the tag CI builds " +
            "the release from**.",
        phase = OttoActionPhase.Open,
        minutesLeft = 28,
        run = tagRun,
        inputs = inputs,
        isDigestMatching = true,
        trust = OttoActionTrustItem.Verified,
        kid = "UHT9krFuwzMbIf4SSs3gnQ",
        isRunAvailable = true,
        isScreenLockSet = true,
        exitCode = null,
        output = null,
        error = null,
    )
}
