package io.thernal.otto.desktop.home

import io.thernal.otto.core.designsystem.components.ot.OtStateKind
import io.thernal.otto.core.protocol.AskDto
import io.thernal.otto.core.protocol.AgentStatus
import io.thernal.otto.core.protocol.LiveSessionDto
import io.thernal.otto.core.protocol.LiveState
import io.thernal.otto.core.protocol.shownStatus
import io.thernal.otto.core.protocol.PointDto
import io.thernal.otto.desktop.board.Board
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/** What a terminal runs: an agent (Claude Code, Codex) or a plain shell. */
enum class TermKind {
    Claude,
    Codex,
    Shell,
}

/**
 * A terminal of a group: an agent the daemon knows ([macId], [sessionId]) or a shell this window opened ([key] `shell:N`).
 * [now] is what it does or asks now, in its own words; [point] where it waits.
 */
data class HomeTerm(
    val key: String,
    val title: String,
    val state: OtStateKind,
    val now: String,
    val kind: TermKind,
    val macId: String? = null,
    val sessionId: String? = null,
    val account: String? = null,
    val branch: String? = null,
    val cwd: String? = null,
    val finishedAt: Long? = null,
    val since: Long? = null,
    val point: PointDto? = null,
    val ask: Pair<String, AskDto>? = null,
    /** Its turn is not over, or it is to go on by itself, whatever the owner put off. */
    val isMidTurn: Boolean = false,
    /** The title given to its tab, by the owner or an agent: every app shows it. */
    val tabName: String? = null,
    /** Its tab was put in a group it does not work in. */
    val isGuest: Boolean = false,
) {
    /** It can be put off: an agent that waits, not a shell or one at work. */
    val canWait: Boolean get() = sessionId != null && state !in setOf(OtStateKind.Work, OtStateKind.Pending, OtStateKind.Queue, OtStateKind.Idle)
}

/** A group: one repo of a project ("Otto" "mac"), its folder and its terminals as tabs. */
data class HomeGroup(
    val key: String,
    val project: String,
    val name: String,
    val path: String,
    val macId: String?,
    val branch: String?,
    val terms: List<HomeTerm>,
    /** The agents whose tab the owner closed without archiving them: they run on. */
    val hiddenTerms: List<HomeTerm> = emptyList(),
) {
    /** The terminal that needs the owner most. */
    val top: HomeTerm? get() = terms.minByOrNull { it.state.ordinal }

    /** An agent works in its checkout: a new one should take a worktree. */
    val isBusy: Boolean get() = terms.any { it.isMidTurn && !it.isGuest }
}

/** A project of the vault's hubs, with its open groups. */
data class HomeProject(
    val name: String,
    val groups: List<HomeGroup>,
    /** What the column calls it: the owner's name for it, else [name]. */
    val label: String = name,
) {
    val terms: List<HomeTerm> get() = groups.flatMap { it.terms }
}

/** What waits for a look ([kind] Link, File or Term) or was put off ([kind] Later): it leaves only when the owner says done. */
data class HomeLook(
    val key: String,
    val kind: OtStateKind,
    val title: String,
    val line: String,
    val at: Long,
    val term: HomeTerm? = null,
    val url: String? = null,
    val path: String? = null,
) {
    /** The owner can say done: not of a question they put off, which is still asked. */
    val canBeDone: Boolean get() = term == null || term.finishedAt != null
}

/** A computer at the right: its meters, or since when it is offline. */
data class HomeComputer(
    val id: String,
    val name: String,
    val isHere: Boolean,
    val offlineSince: Long?,
    val memory: Pair<Double, Double>?,
    val agents: Pair<Int, Int>?,
    val building: String?,
    val buildingSince: Long?,
    val cpu: Int? = null,
    val storage: Pair<Double, Double>? = null,
)

/** An account's windows: used of five hours and of the week, when each starts again, and the share of today. */
data class HomeAccount(
    val maker: String,
    val name: String,
    val fiveHours: Int?,
    val fiveHoursResets: Long?,
    val week: Int?,
    val weekResets: Long?,
    val today: Int?,
)

/** A closed agent in the archive. */
data class HomeClosed(
    val macId: String,
    val sessionId: String,
    val title: String,
    val where: String,
    val result: String?,
    val closedAt: Long,
)

/** The window's whole content, read from the board. */
data class HomeData(
    val projects: List<HomeProject> = emptyList(),
    val asks: List<HomeTerm> = emptyList(),
    val looks: List<HomeLook> = emptyList(),
    val computers: List<HomeComputer> = emptyList(),
    val accounts: List<HomeAccount> = emptyList(),
    val closed: List<HomeClosed> = emptyList(),
    val hereMacId: String? = null,
    /** The accounts each computer is signed in to, by its id; one never used has no windows yet. */
    val accountsOn: Map<String, List<HomeAccount>> = emptyMap(),
) {
    val groups: List<HomeGroup> get() = projects.flatMap { it.groups }

    /** What waits for a look and was not put off. */
    val newLooks: List<HomeLook> get() = looks.filter { it.kind != OtStateKind.Later }

    /** The accounts [term]'s work can go on in: the others of its computer, the one with the most left first. */
    fun otherAccounts(term: HomeTerm): List<HomeAccount> = accountsOn[term.macId].orEmpty()
        .filter { it.name != term.account }
        .sortedBy { maxOf(it.fiveHours ?: 0, it.week ?: 0) }

    fun group(key: String?): HomeGroup? = groups.firstOrNull { it.key == key }

    fun term(key: String?): HomeTerm? =
        groups.firstNotNullOfOrNull { g -> g.terms.firstOrNull { it.key == key } ?: g.hiddenTerms.firstOrNull { it.key == key } }

    fun groupOf(termKey: String): HomeGroup? =
        groups.firstOrNull { g -> g.terms.any { it.key == termKey } || g.hiddenTerms.any { it.key == termKey } }
}

/** An agent as the one glyph the design draws: what needs the owner by what it asks for, else its status. */
fun LiveSessionDto.toKind(): OtStateKind = when (state) {
    LiveState.Permission -> OtStateKind.Perm
    LiveState.Asks, LiveState.Waiting, LiveState.Stuck -> OtStateKind.Ask
    LiveState.Failed -> OtStateKind.Fail
    LiveState.Working, LiveState.Idle, LiveState.Done -> when (shownStatus()) {
        AgentStatus.Idle -> OtStateKind.Idle
        AgentStatus.Working -> OtStateKind.Work
        AgentStatus.Waiting -> OtStateKind.Ask
        AgentStatus.Pending -> OtStateKind.Pending
        AgentStatus.Done -> OtStateKind.Done
    }
}

private val OFFLINE_AFTER = 3.minutes

/** The group's name in a repo's name: "Otto · mac" is mac; a hub's own folder is named by its last part. */
private fun groupName(repoName: String, path: String): String =
    repoName.substringAfter(" · ", missingDelimiterValue = "").ifBlank { path.trimEnd('/').substringAfterLast('/') }

/**
 * The window's content from [board]: [shells] the terminals this window opened, by group key; [seen] the finished
 * agents the owner said done (by their session and finish), so they leave Waiting; [read] those they opened; [later]
 * what they put off, which waits behind the rest until they say done or it goes on.
 */
fun Board.toHome(
    hereMacId: String?,
    isConnected: Boolean,
    nowMs: Long,
    shells: Map<String, List<HomeTerm>>,
    opened: Map<String, String>,
    seen: Set<String>,
    names: Map<String, String> = emptyMap(),
    hidden: Set<String> = emptySet(),
    read: Set<String> = emptySet(),
    later: Set<String> = emptySet(),
): HomeData {
    val asksBySession = asks.entries.filter { it.value.answer == null && it.value.expiresAt > nowMs }.associateBy({ it.value.sessionId }) { it.key to it.value }
    val accountNames = macs.values.flatMap { mac -> mac.aliases.entries.map { (alias, id) -> id to alias } }.toMap()
    data class Placed(val hub: String, val group: String, val path: String, val macId: String, val term: HomeTerm)
    val placed = live.flatMap { (macId, sessions) ->
        sessions.filter { (_, s) -> s.isInTmux != false && s.parent == null }.map { (sessionId, s) ->
            val repo = s.tab?.group ?: s.repo
            val hub = repo?.hub ?: s.project
            val path = repo?.path ?: s.cwd
            Placed(hub, repo?.let { groupName(it.name, it.path) } ?: s.cwd.trimEnd('/').substringAfterLast('/'), path, macId, s.toTerm(macId, sessionId, asksBySession[sessionId], accountNames))
        }
    }
    val named = { term: HomeTerm ->
        val mark = lookKey(term)
        val state = when {
            !term.canWait -> term.state
            mark in later -> OtStateKind.Later
            term.state == OtStateKind.Done && (mark in read || mark in seen) -> OtStateKind.Seen
            else -> term.state
        }
        term.copy(title = names["t:" + term.key] ?: term.title, state = state)
    }
    val groups = placed.groupBy { "${it.hub}/${it.group}" }.map { (key, list) ->
        val first = list.first()
        val agents = list.map { named(it.term) }.sortedBy { it.since ?: Long.MAX_VALUE }
        HomeGroup(
            key = key,
            project = first.hub,
            name = names["g:$key"] ?: first.group,
            path = first.path,
            macId = first.macId,
            branch = list.firstNotNullOfOrNull { p -> p.term.branch.takeIf { p.term.cwd == null || p.term.cwd == p.path } } ?: list.firstNotNullOfOrNull { it.term.branch },
            terms = agents.filter { it.key !in hidden } + shells[key].orEmpty().map(named),
            hiddenTerms = agents.filter { it.key in hidden },
        )
    }.toMutableList()
    // A group with no agent: a project the owner opened here, with this window's shells or none.
    (opened.keys + shells.keys).filter { key -> groups.none { it.key == key } }.distinct().forEach { key ->
        val terms = shells[key].orEmpty()
        val path = opened[key] ?: terms.firstOrNull()?.cwd.orEmpty()
        groups += HomeGroup(key, key.substringBefore('/'), names["g:$key"] ?: key.substringAfter('/'), path, hereMacId, null, terms.map(named))
    }
    val projects = groups.groupBy { it.project }.map { (name, list) -> HomeProject(name, list.sortedBy { it.name.lowercase() }, names["p:$name"] ?: name) }
        // Projects that need the owner, then those that work, then the rest; by name within. Opening or putting off what
        // is finished moves no project.
        .sortedWith(
            compareBy<HomeProject> { p ->
                p.terms.minOfOrNull { if (it.state == OtStateKind.Later || it.state == OtStateKind.Seen) OtStateKind.Done.ordinal else it.state.ordinal } ?: Int.MAX_VALUE
            }.thenBy { it.name.lowercase() },
        )
    // What waits on the owner waits whether its tab is open or not.
    val terms = projects.flatMap { it.terms } + projects.flatMap { p -> p.groups.flatMap { it.hiddenTerms } }
    val asks = terms.filter { it.state in setOf(OtStateKind.Perm, OtStateKind.Ask, OtStateKind.Fail) }.sortedBy { it.state.ordinal }
    val (putOff, rest) = terms.partition { it.state == OtStateKind.Later }
    val finished = rest.filter { t -> t.sessionId != null && t.state in setOf(OtStateKind.Done, OtStateKind.Seen) && lookKey(t) !in seen }
    val looks = finished.sortedByDescending { it.waitsSince }.map { it.toLook(OtStateKind.Term) } +
        putOff.sortedByDescending { it.waitsSince }.map { it.toLook(OtStateKind.Later) }
    val computers = macs.map { (id, mac) ->
        val load = loads[id]
        val isOffline = if (id == hereMacId) !isConnected else nowMs - mac.lastSeenAt >= OFFLINE_AFTER.inWholeMilliseconds
        val slot = load?.slot ?: resources[id]?.build
        HomeComputer(
            id = id,
            name = mac.name,
            isHere = id == hereMacId,
            offlineSince = mac.lastSeenAt.takeIf { isOffline },
            memory = load?.memory?.let { it.usedGb to it.totalGb },
            agents = load?.budget?.let { (load.used ?: 0) to it },
            building = slot?.holder?.label,
            buildingSince = slot?.since,
            cpu = load?.cpu,
            storage = load?.disk?.let { it.usedGb to it.totalGb },
        )
    }.sortedWith(compareBy({ !it.isHere }, { it.name.lowercase() }))
    val account = { id: String, name: String ->
        val l = limits[id]
        HomeAccount(
            maker = "Claude",
            name = name,
            fiveHours = l?.fiveHour?.usedPercentage,
            fiveHoursResets = l?.fiveHour?.resetsAt,
            week = l?.sevenDay?.usedPercentage,
            weekResets = l?.sevenDay?.resetsAt,
            today = l?.day?.let { day -> l.sevenDay?.usedPercentage?.let { week -> todayShare(week, day.weekUsed) } },
        )
    }
    val accounts = limits.keys.map { id -> account(id, accountNames[id] ?: id.take(8)) }.sortedBy { it.name }
    val accountsOn = macs.mapValues { (_, mac) -> mac.aliases.map { (alias, id) -> account(id, alias) } }
    val closed = archive.flatMap { (macId, sessions) ->
        sessions.map { (sessionId, a) ->
            HomeClosed(
                macId = macId,
                sessionId = sessionId,
                title = a.name ?: a.result?.lineSequence()?.firstOrNull()?.take(80) ?: "Claude",
                where = a.repo?.let { "${it.hub} ${groupName(it.name, it.path)}" } ?: "",
                result = a.result,
                closedAt = a.closed ?: a.opened ?: 0L,
            )
        }
    }.sortedByDescending { it.closedAt }
    return HomeData(projects, asks, looks, computers, accounts, closed, hereMacId, accountsOn)
}

/**
 * The share of the day's part of the week spent today: [week] used now, [atStart] used when the day began; a day's even
 * part of the week is a seventh.
 */
private fun todayShare(week: Int, atStart: Int): Int {
    val dayPart = 100.0 / 7.0
    return ((week - atStart).coerceAtLeast(0) / dayPart * 100).toInt()
}

/** A waiting agent's mark: its session and since when it waits, so a new finish or question waits again. */
fun lookKey(term: HomeTerm): String = "${term.sessionId}@${term.waitsSince}"

private val HomeTerm.waitsSince: Long? get() = finishedAt ?: since

private fun HomeTerm.toLook(kind: OtStateKind) = HomeLook(key = lookKey(this), kind = kind, title = title, line = now, at = waitsSince ?: 0L, term = this)

private fun LiveSessionDto.toTerm(macId: String, sessionId: String, ask: Pair<String, AskDto>?, accountNames: Map<String, String>): HomeTerm {
    val kind = toKind()
    val command = point?.command
    val waitsOn = about
    val now = when {
        waitsOn != null -> waitsOn
        ask != null -> ask.second.title.ifBlank { ask.second.text }
        command != null -> command
        else -> lastLine.orEmpty()
    }.lineSequence().firstOrNull { it.isNotBlank() }?.trim().orEmpty()
    return HomeTerm(
        key = "$macId/$sessionId",
        title = tab?.name ?: name?.takeIf { it.isNotBlank() } ?: title?.lineSequence()?.firstOrNull()?.trim()?.takeIf { it.isNotBlank() }?.take(60) ?: "Claude",
        state = kind,
        now = now,
        kind = TermKind.Claude,
        macId = macId,
        sessionId = sessionId,
        account = alias.ifBlank { accountNames[accountId] },
        branch = branch,
        cwd = worktree ?: repo?.path,
        finishedAt = finishedAt ?: if (kind == OtStateKind.Done) since ?: updatedAt else null,
        since = since,
        point = point,
        ask = ask,
        isMidTurn = kind in setOf(OtStateKind.Work, OtStateKind.Pending, OtStateKind.Perm, OtStateKind.Ask),
        tabName = tab?.name,
        isGuest = tab?.group != null,
    )
}

/** A day's heading in the archive: Today, Yesterday, or its date. */
fun dayOf(at: Long, nowMs: Long, zone: TimeZone): String {
    val day = Instant.fromEpochMilliseconds(at).toLocalDateTime(zone).date
    val today = Instant.fromEpochMilliseconds(nowMs).toLocalDateTime(zone).date
    return when (today.toEpochDays() - day.toEpochDays()) {
        0L -> "Today"
        1L -> "Yesterday"
        else -> "${day.dayOfMonth} ${day.month.name.lowercase().replaceFirstChar(Char::uppercase)}"
    }
}

/** A clock's time, `14:12`. */
fun clockOf(at: Long, zone: TimeZone): String {
    val t = Instant.fromEpochMilliseconds(at).toLocalDateTime(zone)
    return "${t.hour.toString().padStart(2, '0')}:${t.minute.toString().padStart(2, '0')}"
}

/** How long ago, as a row's end says it: `now`, `12m`, `3h`, `2d`. */
fun agoOf(at: Long, nowMs: Long): String {
    val minutes = ((nowMs - at) / 60_000).coerceAtLeast(0)
    return when {
        minutes < 1 -> "now"
        minutes < 60 -> "${minutes}m"
        minutes < 60 * 24 -> "${minutes / 60}h"
        else -> "${minutes / (60 * 24)}d"
    }
}

/** When a window starts again: its clock today, else its weekday. */
fun resetOf(at: Long?, nowMs: Long, zone: TimeZone): String? {
    at ?: return null
    val then = Instant.fromEpochMilliseconds(at).toLocalDateTime(zone)
    val today: LocalDate = Instant.fromEpochMilliseconds(nowMs).toLocalDateTime(zone).date
    return if (then.date == today) clockOf(at, zone) else then.dayOfWeek.name.take(3).lowercase().replaceFirstChar(Char::uppercase)
}
