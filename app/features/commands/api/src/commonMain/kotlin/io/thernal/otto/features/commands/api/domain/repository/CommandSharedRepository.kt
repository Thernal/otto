package io.thernal.otto.features.commands.api.domain.repository

import io.thernal.otto.features.commands.api.domain.model.CommandName
import io.thernal.otto.features.commands.api.domain.model.CommandOutcome
import kotlinx.serialization.json.JsonObject

interface CommandSharedRepository {
    /**
     * Signs [name] with this device's key, sends it to the Mac and waits for its end; one no Mac takes soon is
     * withdrawn, so it never runs later. Throws when not sent.
     */
    suspend fun run(
        macId: String,
        name: CommandName,
        args: Map<String, String>,
    ): CommandOutcome

    /**
     * [run] for a command whose arguments are not all strings — `runAction`'s `inputs` is an object; the signed text
     * holds [args] nested, keys sorted at every level.
     */
    suspend fun runJson(
        macId: String,
        name: CommandName,
        args: JsonObject,
    ): CommandOutcome
}
