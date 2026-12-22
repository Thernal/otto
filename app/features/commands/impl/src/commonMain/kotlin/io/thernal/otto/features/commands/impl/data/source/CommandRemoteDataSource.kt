package io.thernal.otto.features.commands.impl.data.source

import io.thernal.otto.core.protocol.CommandDto
import io.thernal.otto.core.protocol.CommandResultDto
import kotlinx.coroutines.flow.Flow

interface CommandRemoteDataSource {
    fun newId(): String

    /** Completes when the server has it; offline it waits for the connection. */
    suspend fun send(
        id: String,
        command: CommandDto,
    )

    /** Takes back a command no Mac took, so a Mac that comes back does not run it; one already taken is gone. */
    suspend fun withdraw(
        macId: String,
        id: String,
    )

    /** The command's result, `null` until the Mac writes one. */
    fun result(id: String): Flow<CommandResultDto?>

    suspend fun removeResult(id: String)
}
