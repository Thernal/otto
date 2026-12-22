package io.thernal.otto.features.home.impl

import io.thernal.otto.features.asks.api.domain.model.Ask
import io.thernal.otto.features.asks.api.domain.model.AskKind
import io.thernal.otto.features.asks.api.domain.model.AskOption
import io.thernal.otto.features.sessions.api.domain.model.AgentRepo
import io.thernal.otto.features.sessions.api.domain.model.LiveSession
import io.thernal.otto.features.sessions.api.domain.model.Mac
import io.thernal.otto.features.sessions.api.domain.model.SessionState
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

internal object HomeFixtures {
    private const val DEFAULT_AGE = 5
    private const val ASK_LIFE_MS = 600_000L

    val NOW = Instant.fromEpochMilliseconds(1_800_000_000_000)

    fun ago(minutes: Int): Long {
        return (NOW - minutes.minutes).toEpochMilliseconds()
    }

    fun mac(
        id: String = "mac",
        name: String = "Quiet Heron",
        seenAt: Long = ago(1),
    ): Mac {
        return Mac(id = id, name = name, aliases = emptyMap(), lastSeenAt = seenAt)
    }

    fun session(
        id: String,
        name: String = id,
        state: SessionState = SessionState.Idle,
        repo: String = "app",
        macId: String = "mac",
        parentId: String? = null,
        since: Long = ago(minutes = DEFAULT_AGE),
        finishedAt: Long? = null,
    ): LiveSession {
        return LiveSession(
            macId = macId,
            id = id,
            accountId = "account",
            alias = "personal",
            project = repo,
            cwd = "/Users/someone/code/$repo",
            state = state,
            title = null,
            lastLine = null,
            model = "claude-opus-4-1",
            context = null,
            isInTmux = true,
            updatedAt = since,
            name = name,
            repo = AgentRepo(hub = "Otto", name = repo, path = "~/code/$repo"),
            parentId = parentId,
            since = since,
            finishedAt = finishedAt,
        )
    }

    fun ask(
        id: String,
        kind: AskKind = AskKind.Permission,
        sessionId: String = "a",
        options: List<AskOption> = emptyList(),
    ): Ask {
        return Ask(
            id = id,
            kind = kind,
            macId = "mac",
            mac = "Quiet Heron",
            sessionId = sessionId,
            accountId = "account",
            alias = "personal",
            project = "app",
            taskId = null,
            title = "Run the tests?",
            text = "Bash: ./gradlew test",
            options = options,
            questions = emptyList(),
            createdAt = ago(minutes = 1),
            expiresAt = NOW.toEpochMilliseconds() + ASK_LIFE_MS,
        )
    }
}
