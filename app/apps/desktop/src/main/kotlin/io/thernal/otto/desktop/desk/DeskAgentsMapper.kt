package io.thernal.otto.desktop.desk

import io.thernal.otto.core.designsystem.components.loadmeter.DsLoadSegment
import io.thernal.otto.core.designsystem.components.state.DsAgentState
import io.thernal.otto.core.designsystem.components.state.DsState
import io.thernal.otto.core.designsystem.foundation.format.age
import io.thernal.otto.core.protocol.AgentRepoDto
import io.thernal.otto.core.protocol.AgentStatus
import io.thernal.otto.core.protocol.AskDto
import io.thernal.otto.core.protocol.LiveSessionDto
import io.thernal.otto.core.protocol.LiveState
import io.thernal.otto.core.protocol.shownStatus
import io.thernal.otto.desktop.board.BoardSource
import io.thernal.otto.desktop.board.BoardState
import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/**
 * The column's agents at [now]. The latest at work comes first: an agent by the latest
 * of it and the agents it started ([latestAtWorkFirst]), a folder by its latest agent.
 */
internal fun BoardState.toDeskAgents(
    now: Instant,
    timeZone: TimeZone,
): DeskAgents {
    val offline = offlineMacs(now)
    val sessions = board.live.flatMap { (mac, byId) -> byId.map { (id, dto) -> Session(DeskAgentRef(mac, id), dto) } }
    val byRef = sessions.associateBy { it.ref }
    val families = sessions.groupBy { it.rootIn(byRef) }
    val latest = families.mapValues { (_, family) -> family.minWith(latestAtWorkFirst) }
    val byLatest = compareBy(comparator = latestAtWorkFirst, selector = latest::getValue)
    val folders = families.keys
        .groupBy { root -> root.folderKey() }
        .entries
        .sortedWith(compareBy(comparator = byLatest, selector = { folder -> folder.value.minWith(byLatest) }))
        .map { (key, roots) ->
            val first = roots.first()
            DeskFolder(
                key = key,
                name = first.shownRepo?.name ?: first.dto.project,
                path = first.path(),
                computer = board.macs[first.ref.macId]?.name.takeIf { board.macs.size > 1 },
                isOffline = first.ref.macId in offline,
                agents = roots.sortedWith(byLatest).map { root ->
                    val kids = (families.getValue(root) - root).sortedWith(latestAtWorkFirst)
                    val children = kids.map { child -> item(child, byRef, now, timeZone).withAsk(board.asks) }
                    item(root, byRef, now, timeZone).withAsk(board.asks).copy(children = children).liftedFrom(kids)
                },
            )
        }
    val needs = sessions
        .filter { it.state.toDsState().let { state -> state == DsState.Needs || state == DsState.Failed } }
        .filter { it.ref.macId !in offline }
        .sortedWith(compareBy({ it.dto.since ?: it.dto.updatedAt }, { it.ref.sessionId }))
        .map { it.ref }
    val everyAgent = folders.flatMap { it.agents }.flatMap { listOf(it) + it.children }
    return DeskAgents(
        folders = folders,
        needs = needs,
        offline = board.macs.filterKeys { it in offline }.values.map { mac ->
            "${mac.name} is not reachable since ${clockOf(mac.lastSeenAt, timeZone)}"
        },
        load = toDeskLoad(offline, everyAgent, now, timeZone),
        loads = toDeskLoads(offline, everyAgent, now, timeZone),
        agreements = toDeskAgreements(),
        computers = toDeskComputers(offline, sessions, timeZone),
        closed = board.archive.flatMap { (macId, closed) ->
            closed.map { (sessionId, agent) -> agent.toDeskClosed(macId, sessionId) }
        },
    )
}

private fun clockOf(millis: Long, timeZone: TimeZone): String {
    val seen = Instant.fromEpochMilliseconds(millis).toLocalDateTime(timeZone).time
    return "${seen.hour.toString().padStart(2, '0')}:${seen.minute.toString().padStart(2, '0')}"
}

private class Session(
    val ref: DeskAgentRef,
    val dto: LiveSessionDto,
)

/** The computers that stopped reporting: this one is here while its daemon answers. */
private fun BoardState.offlineMacs(now: Instant): Set<String> = board.macs.filter { (id, mac) ->
    if (id == macId) !isConnected else now - Instant.fromEpochMilliseconds(mac.lastSeenAt) >= OFFLINE_AFTER
}.keys

/** The first agent of the chain that started this one; a chain that loops ends where it began. */
private fun Session.rootIn(byRef: Map<DeskAgentRef, Session>): Session {
    val seen = mutableSetOf(ref)
    var current = this
    while (true) {
        val parent = current.dto.parent?.let { byRef[DeskAgentRef(current.ref.macId, it)] } ?: return current
        if (!seen.add(parent.ref)) {
            return this
        }
        current = parent
    }
}

private fun Session.folderKey(): String = "repo:${ref.macId}|${shownRepo?.path ?: dto.cwd}"

private fun Session.path(): String = homeRelative(shownRepo?.path ?: dto.cwd)

/** The group it is shown in: the one its tab was put in, else where it works. */
private val Session.shownRepo: AgentRepoDto? get() = dto.tab?.group ?: dto.repo

private fun Session.name(): String = dto.tab?.name ?: dto.name ?: dto.title ?: dto.project

/** Its state as the column says it: what needs the owner by what it asks for, else its status. */
private val Session.state: DsAgentState
    get() = when (dto.state) {
        LiveState.Waiting, LiveState.Asks -> DsAgentState.Asks
        LiveState.Permission -> DsAgentState.Permission
        LiveState.Stuck -> DsAgentState.Stuck
        LiveState.Failed -> DsAgentState.Failed
        LiveState.Working, LiveState.Idle, LiveState.Done -> when (dto.shownStatus()) {
            AgentStatus.Idle -> DsAgentState.Stopped
            AgentStatus.Working -> DsAgentState.Working
            AgentStatus.Waiting -> DsAgentState.Asks
            AgentStatus.Pending -> DsAgentState.Pending
            AgentStatus.Done -> DsAgentState.Done
        }
    }

/** At work, or to go on by itself. */
private val Session.isGoing: Boolean get() = state == DsAgentState.Working || state == DsAgentState.Pending

/**
 * Those at work now first, the last to start on top, then the rest by when they stopped: a row moves only when its
 * agent starts or stops, never while it works.
 */
private val latestAtWorkFirst: Comparator<Session> = compareByDescending<Session> { it.isGoing }
    .thenByDescending { it.dto.since ?: it.dto.updatedAt }
    .thenBy { it.ref.macId }
    .thenBy { it.ref.sessionId }

/** Digits padded, so "Agent 2" comes before "Agent 10". */
internal fun String.sortKey(): String = lowercase().replace(DIGITS) { it.value.padStart(DIGITS_PADDED, '0') }

private fun item(
    session: Session,
    byRef: Map<DeskAgentRef, Session>,
    now: Instant,
    timeZone: TimeZone,
): DeskAgentItem {
    val dto = session.dto
    val state = session.state.toDsState()
    return DeskAgentItem(
        ref = session.ref,
        name = session.name(),
        line = dto.point?.command ?: dto.about ?: dto.lastLine ?: dto.title.orEmpty(),
        branch = dto.branch.orEmpty(),
        age = age(Instant.fromEpochMilliseconds(dto.since ?: dto.updatedAt), now, timeZone),
        state = state,
        stateWord = session.state.word(),
        agentState = session.state,
        repo = dto.repo?.name ?: dto.project,
        path = session.path(),
        model = dto.model?.toModelWord(),
        command = dto.point?.command,
        account = dto.alias,
        context = dto.context,
        parentName = dto.parent?.let { byRef[DeskAgentRef(session.ref.macId, it)]?.name() },
        parent = dto.parent?.let { DeskAgentRef(session.ref.macId, it) }?.takeIf { it in byRef && it != session.ref },
        tag = session.state.tag(),
        tagState = session.state.tag()?.let { state },
        childCount = byRef.values.count { it.isStartedBy(session.ref) },
        descendantCount = byRef.descendantsOf(session.ref),
        isWorktree = dto.worktree != null,
        isFromTerminal = dto.origin == "terminal",
        point = dto.point,
        updatedAt = dto.updatedAt,
        // One that waits for the owner is not merely finished.
        finishedAt = dto.finishedAt.takeIf { session.state == DsAgentState.Done },
        isInTurn = dto.state == LiveState.Working,
    )
}

/** The word of what waits, from the oldest of [kids] that waits when the agent waits for nothing itself. */
private fun DeskAgentItem.liftedFrom(kids: List<Session>): DeskAgentItem {
    if (tag != null) {
        return this
    }
    val waiting = kids.filter { it.state.tag() != null }
        .sortedWith(compareBy({ it.dto.since ?: it.dto.updatedAt }, { it.ref.sessionId }))
    val first = waiting.firstOrNull() ?: return this
    return copy(
        liftedTag = first.state.tag(),
        liftedState = first.state.toDsState(),
        liftedAgentState = first.state,
        liftedWord = first.state.word(),
        liftedNote = if (waiting.size == 1) "from its subagent ${first.name()}" else "from ${waiting.size} of its subagents",
    )
}

private fun DsAgentState.tag(): String? = when (this) {
    DsAgentState.Asks -> "Question"
    DsAgentState.Permission -> "Permission"
    DsAgentState.Stuck -> "Stuck"
    DsAgentState.Failed -> "Failed"
    else -> null
}

private fun Session.isStartedBy(parent: DeskAgentRef): Boolean =
    ref != parent && ref.macId == parent.macId && dto.parent == parent.sessionId

/** The agents [root] started, and those they started in turn. */
private fun Map<DeskAgentRef, Session>.descendantsOf(root: DeskAgentRef): Int {
    val found = mutableSetOf(root)
    var parents = listOf(root)
    while (parents.isNotEmpty()) {
        parents = values.filter { session -> parents.any { session.isStartedBy(it) } && found.add(session.ref) }
            .map { it.ref }
    }
    return found.size - 1
}

private fun BoardState.toDeskComputers(
    offline: Set<String>,
    sessions: List<Session>,
    timeZone: TimeZone,
): List<DeskComputer> = board.macs
    .map { (id, mac) ->
        val own = sessions.filter { it.ref.macId == id }
        val isThis = source == BoardSource.Local && id == macId
        DeskComputer(
            id = id,
            name = mac.name,
            isOnline = id !in offline,
            isThis = isThis,
            accounts = mac.aliases.keys.sorted(),
            workingIn = own.mapNotNull { it.dto.repo?.path?.let(::homeRelative) }.toSet(),
            latestRepo = own.maxByOrNull { it.dto.updatedAt }?.dto?.repo?.path,
            used = board.loads[id]?.used,
            budget = board.loads[id]?.budget,
            offlineSince = clockOf(mac.lastSeenAt, timeZone).takeIf { id in offline },
            segments = board.loads[id]?.holders.orEmpty().filter { it.points > 0 }
                .map { DsLoadSegment(points = it.points, weight = it.points.toLoadWeight()) },
        )
    }
    .sortedWith(compareBy({ !it.isThis }, { it.name.sortKey() }, { it.id }))

/** The ask its point names, while it is still open. */
private fun DeskAgentItem.withAsk(asks: Map<String, AskDto>): DeskAgentItem =
    copy(ask = point?.askId?.let(asks::get)?.takeIf { it.answer == null })

private fun DsAgentState.toDsState(): DsState = when (this) {
    DsAgentState.Asks, DsAgentState.Permission, DsAgentState.Stuck -> DsState.Needs
    DsAgentState.Failed -> DsState.Failed
    DsAgentState.Working -> DsState.Working
    DsAgentState.Pending -> DsState.Pending
    DsAgentState.Finished -> DsState.Finished
    DsAgentState.Done -> DsState.Done
    DsAgentState.Stopped -> DsState.Idle
    DsAgentState.Closed -> DsState.Stopped
    DsAgentState.Offline -> DsState.Offline
}

private fun DsAgentState.word(): String = when (this) {
    DsAgentState.Asks -> "Asks you"
    DsAgentState.Stopped -> "Idle"
    else -> name
}

/** "claude-opus-4-1" and "opus" are both Opus; a model this version does not know keeps its own word. */
internal fun String.toModelWord(): String? =
    KNOWN_MODELS.firstOrNull { contains(it, ignoreCase = true) } ?: takeIf { it.isNotBlank() }

private val DIGITS = Regex("\\d+")
private val KNOWN_MODELS = listOf("Opus", "Sonnet", "Haiku", "Fable")
private const val DIGITS_PADDED = 6
