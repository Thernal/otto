package io.thernal.otto.features.commands.impl.data.repository

import io.thernal.otto.core.domain.failure.Failure
import io.thernal.otto.core.domain.safecall.safeCall
import io.thernal.otto.core.platform.api.domain.ServerClock
import io.thernal.otto.core.protocol.CommandDto
import io.thernal.otto.core.protocol.CommandResultDto
import io.thernal.otto.core.protocol.ResultState
import io.thernal.otto.features.auth.api.domain.repository.AuthSharedRepository
import io.thernal.otto.features.commands.api.domain.model.CommandName
import io.thernal.otto.features.commands.api.domain.model.CommandOutcome
import io.thernal.otto.features.commands.impl.data.mapper.toSignedText
import io.thernal.otto.features.commands.impl.data.mapper.toWireName
import io.thernal.otto.features.commands.impl.data.source.CommandRemoteDataSource
import io.thernal.otto.features.commands.impl.domain.repository.CommandRepository
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

class CommandRepositoryImpl(
    private val authSharedRepository: AuthSharedRepository,
    private val commandRemoteDataSource: CommandRemoteDataSource,
    clock: Clock = Clock.System,
    private val serverClock: ServerClock = ServerClock { clock.now().toEpochMilliseconds() },
) : CommandRepository {
    private val turn = Mutex()

    /** A command on its way: its write, and the listener to its result. */
    private data class Sending(
        val id: String,
        val listening: Job,
        val sending: Deferred<Unit?>,
    )

    override suspend fun run(
        macId: String,
        name: CommandName,
        args: Map<String, String>,
    ): CommandOutcome {
        return runJson(
            macId = macId,
            name = name,
            args = JsonObject(args.mapValues { (_, value) -> JsonPrimitive(value) }),
        )
    }

    override suspend fun runJson(
        macId: String,
        name: CommandName,
        args: JsonObject,
    ): CommandOutcome {
        val result = coroutineScope {
            val results = MutableStateFlow<CommandResultDto?>(null)
            // One at a time up to the write: commands reach the Mac in the order they were given, none waiting for
            // the end of the one before it.
            val (id, listening, sending) = turn.withLock {
                val command = signed(macId = macId, name = name, args = args)
                val id = commandRemoteDataSource.newId()
                Sending(
                    id = id,
                    // Listened to before it goes: the listener's own way to the server is not waited for once the Mac
                    // answered.
                    listening = launch(start = CoroutineStart.UNDISPATCHED) {
                        commandRemoteDataSource.result(id = id).filterNotNull().collect { result ->
                            results.value = result
                        }
                    },
                    sending = async(start = CoroutineStart.UNDISPATCHED) {
                        withTimeoutOrNull(SendTimeout) { commandRemoteDataSource.send(id = id, command = command) }
                    },
                )
            }
            sending.await() ?: run {
                // Offline the write waits for the connection: the withdrawal goes after it.
                withdraw(macId = macId, id = id)
                throw Failure(message = "The command was not sent")
            }

            val result = finalResult(macId = macId, id = id, results = results.filterNotNull())
            listening.cancel()
            if (result != null) {
                // The database keeps a write it started: only the wait for its answer is dropped.
                launch(start = CoroutineStart.UNDISPATCHED) {
                    val _ = safeCall { commandRemoteDataSource.removeResult(id = id) }
                }
                    .cancel()
            }
            result
        }
        return when (result?.state) {
            ResultState.Done -> CommandOutcome.Done(output = result.output, at = result.updatedAt)
            ResultState.Failed -> CommandOutcome.Failed(error = result.error.orEmpty())
            ResultState.Rejected -> CommandOutcome.Rejected(error = result.error.orEmpty())
            ResultState.Running, null -> CommandOutcome.Unanswered
        }
    }

    private suspend fun signed(
        macId: String,
        name: CommandName,
        args: JsonObject,
    ): CommandDto {
        val deviceId = authSharedRepository.pairedDeviceId().first() ?: throw Failure(message = "Not paired")
        val issuedAt = serverClock.now()
        val unsigned = CommandDto(
            macId = macId,
            deviceId = deviceId,
            name = name.toWireName(),
            args = args,
            issuedAt = issuedAt,
            expiresAt = issuedAt + Lifetime.inWholeMilliseconds,
            signature = "",
        )
        return unsigned.copy(signature = authSharedRepository.sign(text = unsigned.toSignedText()))
    }

    /**
     * The Mac marks a command running as it takes it, or ends it at once: one not taken soon is on a Mac that is off, and is withdrawn
     * — unless that Mac took it meanwhile; one taken runs at most until it would have expired.
     */
    private suspend fun finalResult(
        macId: String,
        id: String,
        results: Flow<CommandResultDto>,
    ): CommandResultDto? {
        withTimeoutOrNull(TakeTimeout) { results.first() }
            ?: run {
                withdraw(macId = macId, id = id)
                withTimeoutOrNull(WithdrawGrace) { results.first() }
            }
            ?: return null
        return withTimeoutOrNull(Lifetime) { results.first { result -> result.state != ResultState.Running } }
    }

    /**
     * Best effort, waited on only briefly: the database keeps a write it started, so offline the delete stays queued
     * for the connection; one the Mac already took is gone.
     */
    private suspend fun withdraw(
        macId: String,
        id: String,
    ) {
        withTimeoutOrNull(WithdrawWait) { safeCall { commandRemoteDataSource.withdraw(macId = macId, id = id) } }
    }
}

private val Lifetime = 5.minutes
private val SendTimeout = 15.seconds
private val TakeTimeout = 30.seconds

private val WithdrawWait = 1.seconds

/** A Mac that took the command as it was withdrawn marks it running within this. */
private val WithdrawGrace = 5.seconds
