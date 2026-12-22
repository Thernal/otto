package io.thernal.otto.desktop.desk

import io.thernal.otto.core.daemon.ChatRole
import io.thernal.otto.core.protocol.ActionDto
import io.thernal.otto.core.protocol.ActionKind
import io.thernal.otto.core.protocol.ActionRunDto
import io.thernal.otto.core.protocol.ActionState
import io.thernal.otto.core.protocol.AskDto
import io.thernal.otto.core.protocol.AskKind
import io.thernal.otto.core.protocol.AskOptionDto
import io.thernal.otto.core.protocol.AskQuestionDto
import io.thernal.otto.core.protocol.AskQuestionOptionDto
import io.thernal.otto.core.protocol.AssistantDto
import io.thernal.otto.core.protocol.AssistantState
import io.thernal.otto.core.protocol.LimitDayDto
import io.thernal.otto.core.protocol.LimitWindowDto
import io.thernal.otto.core.protocol.LimitsDto
import io.thernal.otto.core.protocol.LiveSessionDto
import io.thernal.otto.core.protocol.LiveState
import io.thernal.otto.core.protocol.MacDto
import io.thernal.otto.core.protocol.ResourceHolderDto
import io.thernal.otto.core.protocol.ResourceSlotDto
import io.thernal.otto.core.protocol.ResourcesDto
import io.thernal.otto.core.protocol.TaskDto
import io.thernal.otto.core.protocol.TaskState
import io.thernal.otto.core.protocol.TaskWorkerDto
import io.thernal.otto.desktop.Row
import io.thernal.otto.desktop.board.Board
import io.thernal.otto.desktop.board.BoardState
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.datetime.TimeZone

/** The spec's dealt and clear data (§5.1, §5.2), at a fixed moment in UTC. */
object DeskFixtures {
    val timeZone: TimeZone = TimeZone.UTC
    val now: Instant = Instant.parse("2026-11-20T10:05:00Z")
    private const val MAC = "m1"

    private fun ago(duration: Duration): Long = (now - duration).toEpochMilliseconds()

    private fun ahead(duration: Duration): Long = (now + duration).toEpochMilliseconds()

    private fun worker(alias: String, project: String, state: LiveState, line: String) =
        TaskWorkerDto(macId = MAC, alias = alias, project = project, state = state, lastLine = line)

    private fun task(
        title: String,
        state: TaskState,
        started: Duration,
        workers: Map<String, TaskWorkerDto>,
        updated: Duration = 1.minutes,
        project: String? = null,
    ) = TaskDto(
        title = title,
        project = project,
        state = state,
        workers = workers,
        createdAt = ago(started),
        updatedAt = ago(updated),
    )

    private fun session(
        alias: String,
        project: String,
        state: LiveState,
        title: String,
        line: String,
        context: Int,
        updated: Duration,
    ) = LiveSessionDto(
        accountId = "acc-$alias",
        alias = alias,
        project = project,
        cwd = "~/$project",
        state = state,
        title = title,
        lastLine = line,
        context = context,
        updatedAt = ago(updated),
    )

    private fun ask(
        kind: AskKind,
        taskId: String,
        sessionId: String,
        project: String,
        title: String,
        text: String,
        age: Duration,
        options: List<AskOptionDto>? = null,
        questions: List<AskQuestionDto>? = null,
    ) = AskDto(
        kind = kind,
        macId = MAC,
        mac = "home-mac",
        sessionId = sessionId,
        accountId = "acc-work",
        alias = "work",
        project = project,
        taskId = taskId,
        title = title,
        text = text,
        options = options,
        questions = questions,
        createdAt = ago(age),
        expiresAt = ahead(1.hours),
    )

    private val limits = mapOf(
        "acc-personal" to limit(used5 = 28, used7 = 59, resets = 2.hours, dayFrom = 50),
        "acc-client" to limit(used5 = 82, used7 = 37, resets = 47.minutes, dayFrom = 20),
        "acc-work" to limit(used5 = 100, used7 = 78, resets = 1.hours, dayFrom = 60),
        "acc-freelance" to limit(used5 = 12, used7 = 10, resets = 4.hours),
        "acc-lab" to limit(used5 = 0, used7 = 3, resets = (-1).hours),
    )

    /** [dayFrom]: the week's use when the day began, early this morning; without it nothing was reported today. */
    private fun limit(used5: Int, used7: Int, resets: Duration, dayFrom: Int? = null) = LimitsDto(
        fiveHour = LimitWindowDto(usedPercentage = used5, resetsAt = ahead(resets)),
        sevenDay = LimitWindowDto(usedPercentage = used7, resetsAt = ahead(resets + 24.hours)),
        day = dayFrom?.let { LimitDayDto(startedAt = ago(10.hours), weekUsed = it) },
        updatedAt = ago(1.minutes),
    )

    private val macs = mapOf(
        MAC to MacDto(
            name = "home-mac",
            aliases = mapOf(
                "personal" to "acc-personal",
                "client" to "acc-client",
                "work" to "acc-work",
                "freelance" to "acc-freelance",
                "lab" to "acc-lab",
            ),
            startedAt = ago(48.hours),
            lastSeenAt = ago(1.minutes),
        ),
    )

    /** Four things wait; five workers, three idle, two tasks done today. */
    val dealt: Board = Board(
        macs = macs,
        assistants = mapOf(MAC to AssistantDto(
            macId = MAC,
            mac = "home-mac",
            alias = "personal",
            state = AssistantState.Working,
            lastLine = "Shopfront regress test is at 61 of 140 checks; it waits on your Allow to install the build.",
            updatedAt = ago(2.minutes),
        )),
        tasks = mapOf(
            "act" to task(
                "Shopfront — release 2.4", TaskState.Running, 8.hours,
                mapOf("s-act" to worker("work", "regress-2.4", LiveState.Waiting, "waits")),
            ),
            "dig" to task(
                "Client — payments", TaskState.Running, 7.hours,
                mapOf("s-dig" to worker("client", "mr-482", LiveState.Working, "Read src/payments/RetryPolicy.kt")),
            ),
            "auto" to task(
                "Spares — API v2 migration", TaskState.Running, 6.hours,
                mapOf("s-auto" to worker("freelance", "api-v2", LiveState.Working, "Edit src/api/orders.ts")),
            ),
            "otto" to task(
                "Otto app — inbox", TaskState.Running, 5.hours,
                mapOf(
                    "s-otto" to worker("personal", "otto", LiveState.Working, "./gradlew :features:inbox:impl:test"),
                    "s-i1" to worker("personal", "otto", LiveState.Idle, ""),
                    "s-i2" to worker("personal", "otto", LiveState.Idle, ""),
                    "s-i3" to worker("personal", "otto", LiveState.Idle, ""),
                ),
            ),
            "up" to task(
                "Tester build — upload", TaskState.Failed, 4.hours,
                mapOf("s-up" to worker("work", "tester", LiveState.Failed, "upload refused")),
                updated = 2.hours,
            ),
            "done1" to task("Old — one", TaskState.Done, 9.hours, emptyMap(), updated = 1.hours),
            "done2" to task("Old — two", TaskState.Done, 10.hours, emptyMap(), updated = 2.hours),
        ),
        asks = mapOf(
            "a1" to ask(
                AskKind.Permission, "act", "s-act", "regress-2.4", "Bash",
                "adb -s emulator-5554 install -r app-dev-debug.apk", 16.minutes,
                options = listOf(AskOptionDto("deny", "Deny"), AskOptionDto("allow", "Allow")),
            ),
            "a2" to ask(
                AskKind.Choice, "dig", "s-dig", "mr-482", "Which test account should the worker use?",
                "Both can log in to the staging payments flow; qa-2 has the saved cards.", 12.minutes,
                options = listOf(AskOptionDto("qa-1", "qa-1"), AskOptionDto("qa-2", "qa-2")),
            ),
            "a3" to ask(
                AskKind.Question, "auto", "s-auto", "api-v2", "Keep one more release on v1?",
                "The admin panel still calls /v1/orders. Ship one more release before the switch to v2?", 9.minutes,
                questions = listOf(
                    AskQuestionDto(
                        question = "Keep one more release on v1?",
                        options = listOf(AskQuestionOptionDto("No"), AskQuestionOptionDto("Yes")),
                    ),
                ),
            ),
        ),
        actions = mapOf(
            "x1" to ActionDto(
                macId = MAC,
                mac = "MacBook Pro",
                taskId = "act",
                title = "Tag the Shopfront release",
                purpose = "Tags the tested release branch’s head with the version you give — the tag CI builds the release from.",
                kind = ActionKind.Command,
                run = ActionRunDto(program = "git", cwd = "~/shopfront"),
                digest = "d",
                state = ActionState.Open,
                createdAt = ago(5.minutes),
                expiresAt = ahead(28.minutes),
                updatedAt = ago(5.minutes),
            ),
        ),
        live = mapOf(
            MAC to mapOf(
                "s-act" to session("work", "regress-2.4", LiveState.Waiting, "Regress test of 2.4", "waits: adb install -r app-dev-debug.apk", 42, 16.minutes),
                "s-otto" to session("personal", "otto", LiveState.Working, "Inbox screen — list and tests", "./gradlew :features:inbox:impl:test", 23, 10.seconds),
                "s-auto" to session("freelance", "api-v2", LiveState.Working, "API v2 migration", "Edit src/api/orders.ts", 61, 1.minutes),
                "s-up" to session("work", "tester", LiveState.Failed, "Upload the tester build", "upload refused: the signing key is missing", 18, 2.hours),
                "s-dig" to session("client", "mr-482", LiveState.Working, "Review !482 — payments retry", "Read src/payments/RetryPolicy.kt", 37, 4.minutes),
                "s-i1" to session("personal", "otto", LiveState.Idle, "Idle one", "", 5, 3.hours),
                "s-i2" to session("personal", "otto", LiveState.Idle, "Idle two", "", 5, 3.hours),
                "s-i3" to session("personal", "otto", LiveState.Idle, "Idle three", "", 5, 3.hours),
            ),
        ),
        limits = limits,
        resources = mapOf(
            MAC to ResourcesDto(
                android = ResourceSlotDto(holder = ResourceHolderDto(taskId = "act", label = "regress-2.4"), since = ago(16.minutes), waiting = 1),
                build = ResourceSlotDto(holder = ResourceHolderDto(taskId = "otto", label = "otto"), since = ago(3.minutes), waiting = 2),
                updatedAt = ago(1.minutes),
            ),
        ),
    )

    /**
     * The chat list's data: projects on the tasks, one waiting with a yes/no question, one queued, and tasks closed
     * today, yesterday and on earlier days.
     */
    val chats: Board = dealt.copy(
        tasks = dealt.tasks.mapValues { (id, task) ->
            val project = mapOf("act" to "shopfront", "dig" to "client", "auto" to "spares", "otto" to "otto", "up" to "tester")[id]
            task.copy(project = project)
        } + mapOf(
            "auto" to dealt.tasks.getValue("auto").copy(
                project = "spares",
                state = TaskState.Waiting,
                waitingOn = "Keep one more release on v1?",
            ),
            "docs" to task("Docs — changelog for 2.4", TaskState.Queued, 3.hours, emptyMap(), project = "shopfront"),
            "y1" to task("Client — MR 470 review", TaskState.Done, 30.hours, emptyMap(), updated = 20.hours, project = "client"),
            "e1" to task("Otto app — pairing screen", TaskState.Done, 6.days, emptyMap(), updated = 4.days, project = "otto"),
            "e2" to task("Spares — webhook retries", TaskState.Failed, 5.days, emptyMap(), updated = 3.days),
            "e3" to task("Shopfront — 2.3 hotfix", TaskState.Done, 10.days, emptyMap(), updated = 9.days, project = "shopfront"),
        ),
    )

    /** Nothing waits: two workers moving, four idle, three tasks done today. */
    val clear: Board = dealt.copy(
        assistants = dealt.assistants.mapValues { (_, otto) ->
            otto.copy(
            state = AssistantState.Idle,
            lastLine = "Nothing needs you. Otto app and Spares are moving; I’ll write when one finishes.",
            updatedAt = ago(6.minutes),
            )
        },
        // Shopfront is done, from before today: the chat's 10:02 line is still its own, and wears its tag.
        tasks = dealt.tasks.filterKeys { it in setOf("otto", "auto", "done1", "done2") } +
            ("act" to task("Shopfront — release 2.4", TaskState.Done, 40.hours, emptyMap(), updated = 30.hours)) +
            ("done3" to task("Old — three", TaskState.Done, 11.hours, emptyMap(), updated = 3.hours)),
        asks = emptyMap(),
        actions = emptyMap(),
        live = dealt.live.mapValues { (_, sessions) -> sessions.filterKeys { it in setOf("s-otto", "s-auto", "s-i1", "s-i2", "s-i3") } },
        resources = mapOf(
            MAC to ResourcesDto(
                build = ResourceSlotDto(holder = ResourceHolderDto(taskId = "otto", label = "otto"), since = ago(1.minutes)),
                updatedAt = ago(1.minutes),
            ),
        ),
    ).let { board ->
        board.copy(
            tasks = board.tasks.mapValues { (id, task) ->
                if (id == "otto") {
                    task.copy(workers = task.workers + ("s-i4" to worker("personal", "otto", LiveState.Idle, "")))
                } else {
                    task
                }
            },
            live = board.live.mapValues { (_, sessions) ->
                sessions + ("s-i4" to session("personal", "otto", LiveState.Idle, "Idle four", "", 5, 3.hours))
            },
        )
    }

    private const val LONG_TASK = "Shopfront — release candidate 2.4.0-rc.3 for the internal track"
    private const val LONG_SUFFIX =
        " --continue --stacktrace --info --scan -Pandroid.testInstrumentationRunnerArguments.class=io.shopfront.RegressSuite"
    private const val IDLE_MANY = 48
    private const val DONE_MANY = 120
    private const val WAITING_MANY = 116
    private val LONG_TITLES = mapOf(
        "s-act" to "Regress test of the 2.4.0 release candidate on the leased emulator, every flow",
        "s-otto" to "Inbox screen — the list, its filters, the read state and the tests for each",
        "s-auto" to "API v2 migration: orders, payments, refunds, the admin panel and the mobile clients",
    )
    private val LONG_AGES = mapOf("s-act" to 59.minutes, "s-otto" to 23.hours, "s-auto" to 12.days)

    /** The spec's worst-case text (§5.4): long names, titles and lines, ages of four characters, counts past 99. */
    val long: Board = dealt.copy(
        macs = macs.mapValues { (_, mac) ->
            mac.copy(aliases = mac.aliases.mapKeys { (alias, _) -> "$alias-account-2026" })
        },
        tasks = dealt.tasks.mapValues { (id, task) ->
            when (id) {
                "act" -> task.copy(title = LONG_TASK, updatedAt = ago(59.minutes))
                "otto" -> task.copy(
                    workers = task.workers + (1..IDLE_MANY).associate { n ->
                        "s-idle-$n" to worker("personal", "otto", LiveState.Idle, "")
                    },
                )
                else -> task
            }
        } + (1..DONE_MANY).associate { n ->
            "done-many-$n" to task("Done $n", TaskState.Done, 12.hours, emptyMap(), updated = 1.hours)
        } + (1..WAITING_MANY).associate { n ->
            "wait-many-$n" to task("Waits $n", TaskState.Waiting, 1.hours, emptyMap(), updated = 1.minutes)
                .copy(waitingOn = "Which of the two?")
        },
        asks = dealt.asks.mapValues { (id, ask) ->
            if (id == "a1") {
                ask.copy(
                    project = "regress-test-of-the-release-candidate",
                    title = "Install the dev build of Shopfront 2.4.0-rc.3 on the emulator the regress test leased",
                    text = "adb -s emulator-5554 install -r -t -g ~/Projects/Shopfront/app/build/outputs/apk/dev/debug/" +
                        "app-dev-debug-2.4.0-rc.3.apk && adb shell am start -n io.shopfront.dev/.MainActivity",
                    createdAt = ago(59.minutes),
                )
            } else {
                ask
            }
        },
        live = dealt.live.mapValues { (_, sessions) ->
            sessions.mapValues { (id, session) ->
                val title = LONG_TITLES[id]
                if (title == null) {
                    session
                } else {
                    session.copy(
                        title = title,
                        lastLine = session.lastLine + LONG_SUFFIX,
                        alias = "freelance-clients-2026",
                        updatedAt = ago(LONG_AGES.getValue(id)),
                    )
                }
            }
        },
        resources = mapOf(
            MAC to ResourcesDto(
                android = ResourceSlotDto(holder = ResourceHolderDto(taskId = "act", label = "regress-2.4"), since = ago(16.minutes), waiting = 12),
                ios = ResourceSlotDto(holder = ResourceHolderDto(taskId = "act", label = "regress-2.4"), since = ago(12.days)),
                build = ResourceSlotDto(holder = ResourceHolderDto(taskId = "act", label = "regress-2.4"), since = ago(3.minutes), waiting = 120),
                updatedAt = ago(1.minutes),
            ),
        ),
    )


    fun state(board: Board): BoardState = BoardState(board = board, isConnected = true)

    /** The chat of the spec's dealt state. */
    val chat: List<Row> = listOf(
        Row("1", ChatRole.Assistant, "Spares worker: the admin panel still calls `/v1/orders`.", "", at("09:50"), "auto"),
        Row("2", ChatRole.Owner, "Hansı ekranlar hələ v1-dədir?", "", at("09:51")),
        Row("3", ChatRole.Assistant, "Yalnız sifarişlər siyahısı. Bir buraxılış da v1-də saxlayaq?", "", at("09:52"), "auto"),
        Row("4", ChatRole.Assistant, "Inbox işi növbədədir; Shopfront bitəndə başlayacaq.", "", at("09:55"), "otto"),
        Row("7", ChatRole.Event, "Spares worker resumed.", "", at("09:54"), "auto"),
        Row("5", ChatRole.Assistant, "Shopfront regress testi 140 yoxlamadan 61-dədir; build-i quraşdırmaq üçün icazənizi gözləyir.", "", at("10:02"), "act"),
    )

    private fun at(clock: String): Long = Instant.parse("2026-11-20T${clock}:00Z").toEpochMilliseconds()
}
