package io.thernal.otto.features.otto.impl

import io.thernal.otto.features.asks.api.domain.model.Ask
import io.thernal.otto.features.asks.api.domain.model.AskKind
import io.thernal.otto.features.auth.api.domain.model.MacPin
import io.thernal.otto.features.otto.impl.data.mapper.toDigest
import io.thernal.otto.features.otto.impl.data.source.OttoSignatureVerifier
import io.thernal.otto.features.otto.impl.domain.model.OttoAction
import io.thernal.otto.features.otto.impl.domain.model.OttoActionArg
import io.thernal.otto.features.otto.impl.domain.model.OttoActionInput
import io.thernal.otto.features.otto.impl.domain.model.OttoActionInputKind
import io.thernal.otto.features.otto.impl.domain.model.OttoActionRun
import io.thernal.otto.features.otto.impl.domain.model.OttoActionState
import io.thernal.otto.features.otto.impl.domain.model.OttoActionTrust
import io.thernal.otto.features.otto.impl.domain.model.OttoDelivery
import io.thernal.otto.features.otto.impl.domain.model.OttoMessage
import io.thernal.otto.features.otto.impl.domain.model.OttoProfile
import io.thernal.otto.features.otto.impl.domain.model.OttoRole
import io.thernal.otto.features.otto.impl.domain.model.OttoTask
import io.thernal.otto.features.otto.impl.domain.model.OttoTaskState
import io.thernal.otto.features.otto.impl.domain.model.OttoWorker
import io.thernal.otto.features.otto.impl.domain.model.OttoWorkerState

internal object OttoFixtures {
    const val OTTO_MAC = "home-mac"
    const val KID = "kid-of-the-mac-keys-01"
    const val SIGN_KEY = "the-mac-sign-key"
    const val SIGNATURE = "the-mac-signature"

    /** Takes [SIGNATURE] by [SIGN_KEY] over any text, and nothing else: the repository's checks without the crypto. */
    val verifier = OttoSignatureVerifier { key, _, signature -> key == SIGN_KEY && signature == SIGNATURE }

    fun pin(kid: String = KID): MacPin {
        return MacPin(kid = kid, seal = "the-mac-seal-key", sign = SIGN_KEY)
    }

    fun task(
        id: String,
        state: OttoTaskState = OttoTaskState.Running,
        title: String = id,
        summary: String? = null,
        waitingOn: String? = null,
        profile: OttoProfile = OttoProfile.Personal,
        updatedAt: Long = 0L,
        createdAt: Long = 0L,
        sessionId: String? = null,
    ): OttoTask {
        return OttoTask(
            id = id,
            title = title,
            project = null,
            state = state,
            summary = summary,
            waitingOn = waitingOn,
            workers = listOfNotNull(sessionId?.let { session -> worker(sessionId = session) }),
            workbench = null,
            profile = profile,
            createdAt = createdAt,
            updatedAt = updatedAt,
        )
    }

    fun worker(sessionId: String): OttoWorker {
        return OttoWorker(
            sessionId = sessionId,
            macId = OTTO_MAC,
            alias = "personal",
            project = "otto",
            state = OttoWorkerState.Waiting,
            lastLine = null,
            isTyping = false,
        )
    }

    fun ask(
        id: String,
        title: String = "Bash",
        macId: String = OTTO_MAC,
        taskId: String? = null,
        sessionId: String = "session-of-$id",
    ): Ask {
        return Ask(
            id = id,
            kind = AskKind.Permission,
            macId = macId,
            mac = macId,
            sessionId = sessionId,
            accountId = "a",
            alias = "personal",
            project = "otto",
            taskId = taskId,
            title = title,
            text = "ls",
            options = emptyList(),
            questions = emptyList(),
            createdAt = 0L,
            expiresAt = Long.MAX_VALUE,
        )
    }

    fun message(
        id: String,
        taskId: String?,
        createdAt: Long,
        text: String = "text $id",
        role: OttoRole = OttoRole.Assistant,
        actionId: String? = null,
    ): OttoMessage {
        return OttoMessage(
            id = id,
            role = role,
            text = text,
            taskId = taskId,
            source = null,
            createdAt = createdAt,
            delivery = OttoDelivery.Delivered,
            actionId = actionId,
        )
    }

    /**
     * A card that tags a release: two inputs, a text and a choice; its digests are the phone's own. It is signed with
     * [SIGNATURE] by the keys [KID] names — the signature only [verifier] takes — and verified unless [trust] says not.
     */
    fun action(
        id: String = "-action",
        state: OttoActionState = OttoActionState.Open,
        taskId: String? = null,
        macId: String = OTTO_MAC,
        title: String = "Tag the release",
        expiresAt: Long = Long.MAX_VALUE,
        digest: String? = null,
        run: OttoActionRun = tagRun(),
        inputs: List<OttoActionInput> = tagInputs(),
        trust: OttoActionTrust = OttoActionTrust.Verified,
    ): OttoAction {
        val card = OttoAction(
            id = id,
            macId = macId,
            mac = "MacBook Pro",
            taskId = taskId,
            title = title,
            purpose = "The tag **CI** builds from.",
            run = run,
            inputs = inputs,
            digest = "",
            computedDigest = "",
            state = state,
            result = null,
            createdAt = 0L,
            expiresAt = expiresAt,
            updatedAt = 0L,
            kid = KID,
            signature = SIGNATURE,
            trust = trust,
        )
        val computed = card.toDigest()
        return card.copy(digest = digest ?: computed, computedDigest = computed)
    }

    fun tagRun(): OttoActionRun {
        return OttoActionRun(
            program = "/opt/homebrew/bin/git",
            args = listOf(
                OttoActionArg.Value(value = "tag"),
                OttoActionArg.Value(value = "-a"),
                OttoActionArg.Input(id = "version"),
                OttoActionArg.Value(value = "-m"),
                OttoActionArg.Input(id = "notes"),
            ),
            cwd = "~/Desktop/Projects/Shopfront",
            script = null,
        )
    }

    fun tagInputs(): List<OttoActionInput> {
        return listOf(
            OttoActionInput(
                id = "version",
                label = "Version",
                kind = OttoActionInputKind.Text,
                placeholder = "2.4.0",
                options = emptyList(),
            ),
            OttoActionInput(
                id = "notes",
                label = "Release notes",
                kind = OttoActionInputKind.Choice,
                placeholder = null,
                options = listOf("Fixes", "New features"),
            ),
        )
    }
}
