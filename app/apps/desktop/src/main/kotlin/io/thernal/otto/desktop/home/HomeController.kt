package io.thernal.otto.desktop.home

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.thernal.otto.core.daemon.CommandResult
import io.thernal.otto.core.daemon.OttoInstance
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/** A repo the daemon knows from the vault's hubs, as the project key offers it. */
data class HubRepo(val hub: String, val name: String, val path: String)

/** A worktree on this computer, with why it can or cannot go. */
data class HomeTree(
    val path: String,
    val branch: String,
    val where: String,
    val why: String,
    val bytes: Long,
    val canGo: Boolean,
)

/**
 * What the window does through the daemon and on this computer: start, close and continue agents, search the archive,
 * read the hubs' repos and the worktrees, clean them.
 */
@Stable
class HomeController(
    private val scope: CoroutineScope,
    private val state: HomeState,
    private val command: suspend (String, Map<String, String>) -> CommandResult,
) {
    var hubs by mutableStateOf<List<HubRepo>>(emptyList())
        private set
    var found by mutableStateOf<List<HomeClosed>?>(null)
        private set
    var trees by mutableStateOf<List<HomeTree>?>(null)
        private set
    var isCleaning by mutableStateOf(false)
        private set
    private var searching: Job? = null

    /** The folders agents work in now: a worktree with one is never offered for cleaning. */
    var livePaths: Set<String> = emptySet()
    private val json = Json { ignoreUnknownKeys = true }

    /** The names given to the daemon, by the tab's key: `null` once it has them. */
    private val handed = mutableMapOf<String, String?>()

    fun start() {
        state.onOwnName = ::giveOwnName
        scope.launch {
            readHubs()
            while (true) {
                scanTrees(hubs.map { it.path })
                delay(TREES_EVERY_MS)
            }
        }
    }

    /**
     * Starts the agent the owner wrote, on [account]. Its terminal is awaited; what was written stays when the daemon
     * does not start it.
     */
    fun startAgent(draft: AgentDraft, account: String?) {
        val path = draft.path ?: return
        val project = draft.project ?: return
        if (draft.isStarting) return
        state.draft = draft.copy(isStarting = true)
        val args = buildMap {
            draft.macId?.let { put("macId", it) }
            put("path", path)
            draft.isInWorktree?.let { put("where", if (it) "worktree" else "checkout") }
            account?.let { put("account", it) }
            draft.task.trim().takeIf { it.isNotEmpty() }?.let { put("message", it) }
        }
        scope.launch {
            when (val result = command("agentStart", args)) {
                is CommandResult.Done -> {
                    val session = sessionIn(result.message)
                    state.awaited = session?.let { "${draft.macId}/$it" }
                    // Kept for the next: where it opens and how, not what it was asked.
                    state.draft = draft.copy(task = "")
                    state.say("Started in ${projectName(project)}")
                    if (session == null && state.page == HomePage.NewAgent) state.page = HomePage.Otto
                }
                is CommandResult.Failed -> {
                    state.draft = state.draft.copy(isStarting = false)
                    state.say("Not started: ${result.reason}")
                }
            }
        }
    }

    /** The project [folder] is, and its path as the daemon writes it: the hub that holds it, else the folder itself. */
    fun projectOf(folder: File): Pair<String, String> {
        val home = System.getProperty("user.home")
        val path = folder.path.trimEnd('/').let { if (it == home || it.startsWith("$home/")) "~" + it.removePrefix(home) else it }
        val hub = hubs.filter { path == it.path || path.startsWith(it.path + "/") }.maxByOrNull { it.path.length }
        return (hub?.hub ?: path) to path
    }

    /** Closes [term]'s agent; the daemon archives it first. */
    fun closeAgent(term: HomeTerm) {
        val macId = term.macId ?: return
        val sessionId = term.sessionId ?: return
        scope.launch {
            when (val result = command("agentClose", mapOf("macId" to macId, "sessionId" to sessionId, "children" to "close"))) {
                is CommandResult.Done -> state.say("${term.title} is in the archive")
                is CommandResult.Failed -> state.say("Not closed: ${result.reason}")
            }
        }
    }

    /**
     * Hands the daemon the names this window holds for the agents among [terms], those of an older window included, and
     * lets each go once the agent's own record shows one. A name the daemon does not take stays this window's.
     */
    fun handNames(terms: List<HomeTerm>) {
        terms.forEach { term ->
            val key = "t:" + term.key
            val name = state.names[key]?.takeIf { term.sessionId != null && term.macId != null } ?: return@forEach
            if (key in handed && handed[key] == null) {
                if (term.tabName != null) {
                    handed -= key
                    state.keepName(key, "")
                }
                return@forEach
            }
            if (handed[key] == name) return@forEach
            handed[key] = name
            scope.launch {
                val isTaken = renameTab(term.key, name) is CommandResult.Done
                if (isTaken && state.names[key] == name) handed[key] = null
            }
        }
    }

    private fun giveOwnName(key: String) {
        handed -= key
        val term = key.removePrefix("t:").takeIf { key.startsWith("t:") && '/' in it } ?: return
        scope.launch {
            val result = renameTab(term, "")
            if (result is CommandResult.Failed) state.say("Not renamed: ${result.reason}")
        }
    }

    /** [term]: a terminal's key, `macId/sessionId`. */
    private suspend fun renameTab(term: String, name: String): CommandResult =
        command("agentRename", mapOf("macId" to term.substringBefore('/'), "sessionId" to term.substringAfter('/'), "name" to name))

    /** Moves [term]'s work to [account] of its computer: a new chat goes on from a handover, the old one is archived. */
    fun moveAgent(term: HomeTerm, account: String) {
        val macId = term.macId ?: return
        val sessionId = term.sessionId ?: return
        state.say("Moving ${term.title} to $account: its handover is written first")
        scope.launch {
            when (val result = command("switchAlias", mapOf("macId" to macId, "sessionId" to sessionId, "alias" to account))) {
                is CommandResult.Done -> {
                    sessionIn(result.message)?.let { state.follow(term.key, "$macId/$it") }
                    state.say("${term.title} goes on in $account")
                }
                is CommandResult.Failed -> state.say("Not moved: ${result.reason}")
            }
        }
    }

    /** The session a command's output names. */
    private fun sessionIn(output: String?): String? = runCatching {
        json.parseToJsonElement(output.orEmpty()).jsonObject["sessionId"]?.jsonPrimitive?.contentOrNull
    }.getOrNull()

    /** Searches every computer's archive for [words]; an empty search clears what was found. */
    fun search(words: String, macIds: List<String>) {
        searching?.cancel()
        if (words.isBlank()) {
            found = null
            return
        }
        searching = scope.launch {
            delay(SEARCH_REST_MS)
            found = macIds.flatMap { macId ->
                val result = command("archiveSearch", mapOf("macId" to macId, "q" to words.trim()))
                (result as? CommandResult.Done)?.let { parseFound(macId, it.message) }.orEmpty()
            }.sortedByDescending { it.closedAt }
        }
    }

    private fun parseFound(macId: String, text: String): List<HomeClosed> = runCatching {
        json.parseToJsonElement(text).jsonObject["results"]!!.jsonArray.mapNotNull { item ->
            val o = item as? JsonObject ?: return@mapNotNull null
            val repo = o["repo"] as? JsonObject
            val hub = repo?.get("hub")?.jsonPrimitive?.contentOrNull
            val repoName = repo?.get("name")?.jsonPrimitive?.contentOrNull
            val result = o["result"]?.jsonPrimitive?.contentOrNull
            HomeClosed(
                macId = macId,
                sessionId = o["sessionId"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null,
                title = o["name"]?.jsonPrimitive?.contentOrNull ?: result?.lineSequence()?.firstOrNull()?.take(80) ?: "Claude",
                project = hub,
                where = listOfNotNull(hub, repoName?.substringAfter(" · ", "")?.ifBlank { null }).joinToString(" "),
                result = result,
                closedAt = o["closed"]?.jsonPrimitive?.longOrNull ?: o["opened"]?.jsonPrimitive?.longOrNull ?: 0L,
            )
        }
    }.getOrDefault(emptyList())

    /**
     * Continues [closed] where it ran: a terminal in its group that resumes the session with the account it ran under,
     * found by its transcript on this computer. (The daemon cannot continue a closed session itself yet.)
     */
    fun continueClosed(closed: HomeClosed, data: HomeData) {
        if (closed.macId != data.hereMacId) {
            state.say("It ran on another computer")
            return
        }
        scope.launch {
            val found = withContext(Dispatchers.IO) { transcriptOf(closed.sessionId) }
            if (found == null) {
                state.say("Its transcript is not on this computer")
                return@launch
            }
            val (configDir, folder) = found
            val project = closed.project ?: projectOf(File(folder)).first
            val key = groupKey(data.hereMacId, project)
            if (data.group(key) == null) state.openProject(project, folder)
            val claude = claudeCommand(File(configDir), File(System.getProperty("user.home")))
            state.newRun(key, closed.title, folder, "$claude --resume ${closed.sessionId}")
        }
    }

    /** Where [sessionId]'s transcript is: its account's config folder and the folder it ran in. */
    private fun transcriptOf(sessionId: String): Pair<String, String>? {
        val home = File(System.getProperty("user.home"))
        accountFolders(home).forEach { config ->
            val projects = File(config, "projects").listFiles { file -> file.isDirectory }.orEmpty()
            projects.forEach { project ->
                val transcript = File(project, "$sessionId.jsonl")
                if (transcript.isFile) {
                    val cwd = transcript.useLines { lines ->
                        lines.take(TRANSCRIPT_HEAD).firstNotNullOfOrNull { line ->
                            runCatching { json.parseToJsonElement(line).jsonObject["cwd"]?.jsonPrimitive?.contentOrNull }.getOrNull()
                        }
                    }
                    return config.path to (cwd ?: home.path)
                }
            }
        }
        return null
    }

    private suspend fun readHubs() {
        val result = command("hubsList", emptyMap()) as? CommandResult.Done ?: return
        hubs = runCatching {
            json.parseToJsonElement(result.message).jsonObject["repos"]!!.jsonArray.mapNotNull { item ->
                val o = item.jsonObject
                if (o["present"]?.jsonPrimitive?.contentOrNull == "false") return@mapNotNull null
                HubRepo(
                    hub = o["hub"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null,
                    name = o["name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null,
                    path = o["path"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null,
                )
            }
        }.getOrDefault(emptyList())
    }

    /** Reads the worktrees of every repo again. */
    fun refreshTrees() {
        scope.launch { scanTrees(hubs.map { it.path }) }
    }

    private suspend fun scanTrees(groupPaths: List<String>) = withContext(Dispatchers.IO) {
        if (groupPaths.isEmpty()) return@withContext
        val found = groupPaths.distinct().flatMap { repoPath ->
            val repo = File(repoPath.expandHome())
            if (!repo.isDirectory) return@flatMap emptyList()
            val list = run(repo, "git", "worktree", "list", "--porcelain") ?: return@flatMap emptyList()
            list.split("\n\n").drop(1).mapNotNull { block ->
                val path = block.lineSequence().firstOrNull { it.startsWith("worktree ") }?.removePrefix("worktree ") ?: return@mapNotNull null
                val branch = block.lineSequence().firstOrNull { it.startsWith("branch ") }?.removePrefix("branch refs/heads/") ?: "detached"
                val dir = File(path)
                if (!dir.isDirectory) return@mapNotNull null
                val dirty = run(dir, "git", "status", "--porcelain")?.lines()?.count { it.isNotBlank() } ?: 0
                val isLive = livePaths.any { live -> live.expandHome().let { it == path || it.startsWith("$path/") } }
                val bytes = run(dir, "du", "-sk", ".")?.trim()?.substringBefore('\t')?.toLongOrNull()?.times(KILOBYTE) ?: 0L
                val home = System.getProperty("user.home")
                val where = repoPath.removePrefix("~/").removePrefix(home).split('/').takeLast(2).joinToString(" ")
                HomeTree(
                    path = path,
                    branch = branch,
                    where = where,
                    why = when {
                        isLive -> "An agent works here"
                        dirty > 0 -> "$dirty file${if (dirty == 1) "" else "s"} not committed"
                        else -> "Nothing uncommitted, its branch stays"
                    },
                    bytes = bytes,
                    canGo = !isLive && dirty == 0,
                )
            }
        }
        trees = found.sortedWith(compareBy({ !it.canGo }, { -it.bytes }))
    }

    /** Removes [paths], each with `otto here clean` (it keeps notes and a branch not merged). */
    fun clean(paths: List<String>) {
        if (paths.isEmpty()) return
        isCleaning = true
        scope.launch {
            val failed = withContext(Dispatchers.IO) { paths.filter { path -> run(File(path), ottoProgram(), "here", "clean") == null } }
            isCleaning = false
            state.say(if (failed.isEmpty()) "Cleaned ${paths.size} worktree${if (paths.size == 1) "" else "s"}" else "${failed.size} not cleaned")
            scanTrees(hubs.map { it.path })
        }
    }

    private fun run(dir: File, vararg command: String): String? = runCatching {
        val builder = ProcessBuilder(*command).directory(dir).redirectErrorStream(false)
        OttoInstance.current.id?.let { builder.environment()[OttoInstance.VARIABLE] = it }
        val process = builder.start()
        val out = process.inputStream.bufferedReader().readText()
        if (!process.waitFor(RUN_SECONDS, TimeUnit.SECONDS)) {
            process.destroy()
            return null
        }
        out.takeIf { process.exitValue() == 0 }
    }.getOrNull()

    private companion object {
        const val SEARCH_REST_MS = 250L
        const val TREES_EVERY_MS = 10 * 60 * 1000L
        const val RUN_SECONDS = 60L
        const val KILOBYTE = 1024L
        const val TRANSCRIPT_HEAD = 40
    }
}
