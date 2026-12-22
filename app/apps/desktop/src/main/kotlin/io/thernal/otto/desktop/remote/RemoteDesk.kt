package io.thernal.otto.desktop.remote

import io.thernal.otto.core.daemon.AskReply
import io.thernal.otto.core.daemon.CommandResult
import io.thernal.otto.core.daemon.LinkEvent
import io.thernal.otto.core.protocol.CommandDto
import io.thernal.otto.core.protocol.CommandResultDto
import io.thernal.otto.core.protocol.DeviceNames
import io.thernal.otto.core.protocol.MacDto
import io.thernal.otto.core.protocol.ProtocolJson
import io.thernal.otto.core.protocol.ResultState
import io.thernal.otto.core.protocol.toCanonicalJson
import io.thernal.otto.desktop.Outcome
import java.io.File
import java.util.UUID
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

/**
 * This desktop as a remote client, for a computer with no daemon (`protocol/local.md` → Remote mode): it signs in with
 * Google as the owner, reads the database as [events] (the daemon's own stream shape, all `src: remote`), answers asks
 * and runs commands signed with its own [DeviceKey]. It reads only once a phone added it as a device: until then
 * [status] carries the QR to show.
 */
class RemoteDesk internal constructor(
    private val folder: File,
    private val google: GoogleSignIn,
    private val session: FirebaseSession,
    private val client: RtdbClient,
    private val key: DeviceKey = DeviceKey(folder),
    private val now: () -> Long = System::currentTimeMillis,
    private val checkMs: Long = CHECK_MS,
    private val linkLifetimeMs: Long = LINK_LIFETIME_MS,
) {
    private val mutable = MutableStateFlow<RemoteStatus>(if (session.isSignedIn.value) RemoteStatus.Active else RemoteStatus.SignedOut)
    private val identity = Identity(File(folder, IDENTITY_FILE))

    /** Where it stands; read by the window to show the sign-in or the QR. */
    val status: StateFlow<RemoteStatus> = mutable.asStateFlow()

    /** The id this desktop has as a device. */
    val deviceId: String get() = identity.read().first

    /** Opens Google's page in the browser and signs in with the owner who answers. */
    suspend fun signIn() {
        mutable.value = RemoteStatus.SigningIn
        try {
            session.signIn(google.signIn())
            mutable.value = RemoteStatus.Active
        } catch (problem: Exception) {
            mutable.value = RemoteStatus.Failed(problem.message ?: "sign-in failed")
        }
    }

    /**
     * The board's events: waits for a sign-in, then for a phone to add this desktop (the QR is in [status] meanwhile),
     * then streams the database. Ends with the failure when the stream cannot go on.
     */
    fun events(): Flow<LinkEvent> = flow {
        while (!session.isSignedIn.value) {
            if (mutable.value !is RemoteStatus.SigningIn && mutable.value !is RemoteStatus.Failed) {
                mutable.value = RemoteStatus.SignedOut
            }
            delay(checkMs)
        }
        while (!isAdded()) {
            delay(checkMs)
        }
        mutable.value = RemoteStatus.Active
        // A sign-in that ends (the refresh token refused) ends the stream at its next event, a ping at the latest.
        emitAll(RemoteLink(client, identity.read().second, now).events().takeWhile { session.isSignedIn.value })
    }

    /** Answers the ask [askId] as this desktop, by a signed command to the computer that asks. */
    suspend fun answer(askId: String, reply: AskReply): Outcome {
        val macId = runCatching { ((client.get("asks/$askId") as? JsonObject)?.get("macId") as? JsonPrimitive)?.contentOrNull }
            .getOrElse { return Outcome.Failed(it.message.orEmpty()) }
            ?: return Outcome.Failed("The ask is closed")
        val args = JsonObject(reply.toJson() + ("askId" to JsonPrimitive(askId)))
        return when (val result = signedCommand(macId, "askAnswer", args)) {
            is CommandResult.Done -> Outcome.Done
            is CommandResult.Failed -> Outcome.Failed(result.reason)
        }
    }

    /**
     * Runs command [name] with [args] on computer [macId], signed: written under `/commands/{macId}`, then its result
     * awaited at `/results/{id}` (30 s for the computer to take it, 5 minutes to finish). Never throws.
     */
    suspend fun command(macId: String, name: String, args: Map<String, String>): CommandResult = if (name == RUN_ACTION) {
        CommandResult.Failed("A card is run from your phone")
    } else {
        signedCommand(macId, name, buildJsonObject { args.forEach { (field, value) -> put(field, value) } })
    }

    private suspend fun signedCommand(macId: String, name: String, args: JsonObject): CommandResult = try {
        val issuedAt = now()
        val unsigned = CommandDto(
            macId = macId,
            deviceId = deviceId,
            name = name,
            args = args,
            issuedAt = issuedAt,
            expiresAt = issuedAt + COMMAND_LIFETIME.inWholeMilliseconds,
            signature = "",
        )
        val command = unsigned.copy(signature = key.sign(unsigned.signedText().toByteArray()))
        val id = UUID.randomUUID().toString()
        client.put("commands/$macId/$id", ProtocolJson.encodeToJsonElement(CommandDto.serializer(), command))
        val result = awaitResult(macId, id)
        client.delete("results/$id")
        when (result?.state) {
            ResultState.Done -> CommandResult.Done(result.output.orEmpty())
            ResultState.Failed, ResultState.Rejected -> CommandResult.Failed(result.error.orEmpty())
            ResultState.Running, null -> CommandResult.Failed("The computer did not answer")
        }
    } catch (problem: Exception) {
        CommandResult.Failed(problem.message ?: "the command could not be sent")
    }

    /** The computer that last reported in, for a command that names none; `null` when none is known. */
    suspend fun anyComputer(): String? {
        val macs = client.get("macs") as? JsonObject ?: return null
        return macs.entries
            .mapNotNull { (id, value) -> runCatching { id to ProtocolJson.decodeFromJsonElement(MacDto.serializer(), value) }.getOrNull() }
            .maxByOrNull { (_, mac) -> mac.lastSeenAt }?.first
    }

    /** Whether a phone added this desktop; while not, [status] holds the QR. */
    private suspend fun isAdded(): Boolean {
        val present = runCatching { client.get("devices/$deviceId") != null }
        present.exceptionOrNull()?.let { mutable.value = RemoteStatus.Failed(it.message ?: "the database cannot be reached") }
        if (present.getOrNull() == true) {
            return true
        }
        if (present.isSuccess) {
            val (id, name) = identity.read()
            val expiresAt = now() + linkLifetimeMs
            val current = mutable.value
            if (current !is RemoteStatus.NeedsAdding || current.expiresAt - now() < linkLifetimeMs / 2) {
                mutable.update { RemoteStatus.NeedsAdding(addLink(id, key.publicKey(), name, expiresAt), expiresAt) }
            }
        }
        return false
    }

    private suspend fun awaitResult(macId: String, id: String): CommandResultDto? {
        val taken = withTimeoutOrNull(TAKE_TIMEOUT) { poll(id) { true } } ?: run {
            client.delete("commands/$macId/$id")
            return null
        }
        if (taken.state != ResultState.Running) {
            return taken
        }
        return withTimeoutOrNull(COMMAND_LIFETIME) { poll(id) { it.state != ResultState.Running } }
    }

    private suspend fun poll(id: String, until: (CommandResultDto) -> Boolean): CommandResultDto {
        while (true) {
            val node = client.get("results/$id")
            val result = node?.let { runCatching { ProtocolJson.decodeFromJsonElement(CommandResultDto.serializer(), it) }.getOrNull() }
            if (result != null && until(result)) {
                return result
            }
            delay(POLL_MS)
        }
    }

    private fun CommandDto.signedText(): String {
        val fields = ProtocolJson.encodeToJsonElement(CommandDto.serializer(), this) as JsonObject
        return JsonObject(fields - "signature" + ("args" to args)).toCanonicalJson()
    }

    /** This desktop's device id and name, made once and kept in [file]. */
    private class Identity(private val file: File) {
        @Volatile private var held: Pair<String, String>? = null

        fun read(): Pair<String, String> = held ?: synchronized(this) {
            held ?: load().also { held = it }
        }

        private fun load(): Pair<String, String> {
            runCatching {
                val fields = file.readText().asObject()
                val id = fields.text("deviceId")
                val name = fields.text("name")
                if (id != null && name != null) return id to name
            }
            val made = newDeviceId() to DeviceNames.default(emptyList())
            file.parentFile?.mkdirs()
            file.writeText(buildJsonObject { put("deviceId", made.first); put("name", made.second) }.toString())
            return made
        }
    }

    companion object {
        /** The remote mode of this machine, from `~/.config/otto/desktop-remote.json`; `null` while that names no whole project. */
        fun open(folder: File): RemoteDesk? {
            val config = RemoteConfig.load(File(folder, CONFIG_FILE)) ?: return null
            val session = FirebaseSession(config, folder)
            return RemoteDesk(folder, GoogleSignIn(config), session, RtdbClient(config.databaseUrl, session::token))
        }
    }
}

private const val RUN_ACTION = "runAction"
private const val CONFIG_FILE = "desktop-remote.json"
private const val IDENTITY_FILE = "desktop-identity.json"
private const val CHECK_MS = 3_000L
private const val POLL_MS = 1_000L
private const val LINK_LIFETIME_MS = 10 * 60_000L
private val COMMAND_LIFETIME = 5.minutes
private val TAKE_TIMEOUT = 30.seconds
