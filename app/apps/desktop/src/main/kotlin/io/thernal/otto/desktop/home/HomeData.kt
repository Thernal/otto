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
    /** A question's menu or a dialog stands in it: what is typed there would answer it. One that only says it waits is at its prompt. */
    val isAtMenu: Boolean = false,
    /** The title given to its tab, by the owner or an agent: every app shows it. */
    val tabName: String? = null,
    /** The repo of its project it works in, when the project has a name for it: "app". */
    val repo: String? = null,
    /** That repo's folder, or the folder it runs in: where a terminal beside it opens. */
    val folder: String? = null,
    /** Its computer's name, when that is another than this one. */
    val computer: String? = null,
) {
    /** It can be put off: an agent that waits, not a shell or one at work. */
    val canWait: Boolean get() = sessionId != null && state !in setOf(OtStateKind.Work, OtStateKind.Pending, OtStateKind.Queue, OtStateKind.Idle)
}

/**
 * A project of one computer ([macId]) with its terminals, in whichever of its repos they work. [project] is its own name
 * (a folder's path for one the vault does not know), [name] what the window calls it, [path] where a terminal opens.
 */
data class HomeGroup(
    val key: String,
    val project: String,
    val name: String,
    val path: String,
    val macId: String?,
    val branch: String?,
    val terms: List<HomeTerm>,
    /** The agents whose row the owner closed without archiving them: they run on. */
    val hiddenTerms: List<HomeTerm> = emptyList(),
    val isHere: Boolean = true,
) {
    /** The terminal that needs the owner most. */
    val top: HomeTerm? get() = terms.minByOrNull { it.state.ordinal }

    /** An agent works in its checkout: a new one should take a worktree. */
    val isBusy: Boolean get() = terms.any { it.isMidTurn }

    /** Its terminals work in more than one of its repos: each says which. */
    val hasRepos: Boolean get() = terms.mapNotNull { it.repo }.distinct().size > 1
}

/** A computer and its projects. */
data class HomeDevice(
    val id: String,
    val name: String,
    val isHere: Boolean,
    val isOffline: Boolean,
    val groups: List<HomeGroup>,
) {
    val terms: List<HomeTerm> get() = groups.flatMap { it.terms }
}

/** A project's key: the same project on two computers is two. */
fun groupKey(macId: String?, project: String): String = "${macId ?: HERE}/$project"

/** What a project is called before the owner names it: its own name, or its folder's. */
fun projectName(project: String): String =
    if (project.startsWith('~') || project.startsWith('/')) project.trimEnd('/').substringAfterLast('/') else project

/** This computer, while its daemon has not said its id. */
const val HERE = "here"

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
    val project: String? = null,
)

/** The window's whole content, read from the board. */
data class HomeData(
    val devices: List<HomeDevice> = emptyList(),
    val asks: List<HomeTerm> = emptyList(),
    val looks: List<HomeLook> = emptyList(),
    val computers: List<HomeComputer> = emptyList(),
    val accounts: List<HomeAccount> = emptyList(),
    val closed: List<HomeClosed> = emptyList(),
    val hereMacId: String? = null,
    /** The accounts each computer is signed in to, by its id; one never used has no windows yet. */
    val accountsOn: Map<String, List<HomeAccount>> = emptyMap(),
) {
    val groups: List<HomeGroup> get() = devices.flatMap { it.groups }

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

/** Where a repo's worktrees stand: in a folder beside it, named after it. */
private const val WORKTREES = ".worktrees/"

/** A repo's part of its name: "Otto · mac" is mac; a hub's own folder is named by its last part. */
fun repoPart(repoName: String, path: String): String =
    repoName.substringAfter(" · ", missingDelimiterValue = "").ifBlank { path.trimEnd('/').substringAfterLast('/') }

/**
 * The window's content from [board]: [shells] the terminals this window opened, by their project's key; [opened] the
 * projects of this computer the owner opened, each with its folder; [seen] the finished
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
    val computerName = { macId: String -> macs[macId]?.name?.takeIf { macId != hereMacId && macs.size > 1 } }
    data class Placed(val project: String, val macId: String, val term: HomeTerm)
    val placed = live.flatMap { (macId, sessions) ->
        sessions.filter { (_, s) -> s.isInTmux != false && s.parent == null }.map { (sessionId, s) ->
            Placed(
                project = s.repo?.hub ?: s.cwd.substringBefore(WORKTREES).trimEnd('/'),
                macId = macId,
                term = s.toTerm(macId, sessionId, asksBySession[sessionId], accountNames).copy(computer = computerName(macId)),
            )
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
    val groups = placed.groupBy { groupKey(it.macId, it.project) }.map { (key, list) ->
        val first = list.first()
        val agents = list.map { named(it.term) }.sortedWith(compareBy({ it.repo?.lowercase().orEmpty() }, { it.since ?: Long.MAX_VALUE }))
        val path = opened[first.project]?.takeIf { first.macId == hereMacId } ?: agents.firstNotNullOfOrNull { it.folder }.orEmpty()
        HomeGroup(
            key = key,
            project = first.project,
            name = names["p:" + first.project] ?: projectName(first.project),
            path = path,
            macId = first.macId,
            branch = agents.firstNotNullOfOrNull { it.branch },
            terms = agents.filter { it.key !in hidden } + shells[key].orEmpty().map(named),
            hiddenTerms = agents.filter { it.key in hidden },
            isHere = hereMacId == null || first.macId == hereMacId,
        )
    }.toMutableList()
    // A project with no agent: one the owner opened here, with this window's shells or none.
    val openedHere = opened.mapKeys { (project, _) -> groupKey(hereMacId, project) }
    (openedHere.keys + shells.keys).filter { key -> groups.none { it.key == key } }.distinct().forEach { key ->
        val project = key.substringAfter('/')
        val terms = shells[key].orEmpty()
        groups += HomeGroup(
            key = key,
            project = project,
            name = names["p:$project"] ?: projectName(project),
            path = openedHere[key] ?: terms.firstOrNull()?.cwd.orEmpty(),
            macId = hereMacId,
            branch = null,
            terms = terms.map(named),
        )
    }
    val isMacOffline = { id: String -> if (id == hereMacId) !isConnected else macs[id]?.let { nowMs - it.lastSeenAt >= OFFLINE_AFTER.inWholeMilliseconds } ?: false }
    val devices = (listOfNotNull(hereMacId) + macs.keys + groups.map { it.macId ?: HERE }).distinct().map { id ->
        HomeDevice(
            id = id,
            name = macs[id]?.name ?: "This computer",
            isHere = hereMacId == null || id == hereMacId,
            isOffline = isMacOffline(id),
            // Projects that need the owner, then those that work, then the rest; by name within. Opening or putting off
            // what is finished moves no project.
            groups = groups.filter { (it.macId ?: HERE) == id }.sortedWith(
                compareBy<HomeGroup> { g ->
                    g.terms.minOfOrNull { if (it.state == OtStateKind.Later || it.state == OtStateKind.Seen) OtStateKind.Done.ordinal else it.state.ordinal } ?: Int.MAX_VALUE
                }.thenBy { it.name.lowercase() },
            ),
        )
    }.sortedWith(compareBy({ !it.isHere }, { it.name.lowercase() }))
    // What waits on the owner waits whether its tab is open or not.
    val terms = devices.flatMap { it.terms } + devices.flatMap { d -> d.groups.flatMap { it.hiddenTerms } }
    val asks = terms.filter { it.state in setOf(OtStateKind.Perm, OtStateKind.Ask, OtStateKind.Fail) }.sortedWith(compareBy({ it.computer != null }, { it.state.ordinal }))
    val (putOff, rest) = terms.partition { it.state == OtStateKind.Later }
    val finished = rest.filter { t -> t.sessionId != null && t.state in setOf(OtStateKind.Done, OtStateKind.Seen) && lookKey(t) !in seen }
    val looks = finished.sortedByDescending { it.waitsSince }.map { it.toLook(OtStateKind.Term) } +
        putOff.sortedByDescending { it.waitsSince }.map { it.toLook(OtStateKind.Later) }
    val computers = macs.map { (id, mac) ->
        val load = loads[id]
        val isOffline = isMacOffline(id)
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
                where = a.repo?.let { "${it.hub} ${repoPart(it.name, it.path)}" } ?: "",
                result = a.result,
                closedAt = a.closed ?: a.opened ?: 0L,
                project = a.repo?.hub,
            )
        }
    }.sortedByDescending { it.closedAt }
    return HomeData(devices, asks, looks, computers, accounts, closed, hereMacId, accountsOn)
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
        isAtMenu = state in setOf(LiveState.Asks, LiveState.Permission, LiveState.Stuck, LiveState.Waiting),
        tabName = tab?.name,
        repo = repo?.let { repoPart(it.name, it.path) },
        folder = repo?.path ?: cwd.substringBefore(WORKTREES),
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
