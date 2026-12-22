package io.thernal.otto.desktop.board

import io.thernal.otto.core.protocol.ActionDto
import io.thernal.otto.core.protocol.AgreementDto
import io.thernal.otto.core.protocol.ArchiveDto
import io.thernal.otto.core.protocol.AskDto
import io.thernal.otto.core.protocol.AssistantDto
import io.thernal.otto.core.protocol.DeviceDto
import io.thernal.otto.core.protocol.LimitsDto
import io.thernal.otto.core.protocol.LiveSessionDto
import io.thernal.otto.core.protocol.LoadDto
import io.thernal.otto.core.protocol.MacDto
import io.thernal.otto.core.protocol.ProtocolJson
import io.thernal.otto.core.protocol.ResourcesDto
import io.thernal.otto.core.protocol.TaskDto
import kotlinx.serialization.KSerializer

/** What the dashboard draws, decoded from the [DeskStore]. */
data class Board(
    val macs: Map<String, MacDto> = emptyMap(),
    /** The owner's phones, by device id. */
    val devices: Map<String, DeviceDto> = emptyMap(),
    /** By computer: the Otto each one runs. */
    val assistants: Map<String, AssistantDto> = emptyMap(),
    val tasks: Map<String, TaskDto> = emptyMap(),
    val asks: Map<String, AskDto> = emptyMap(),
    val actions: Map<String, ActionDto> = emptyMap(),
    /** By Mac, then by session id. */
    val live: Map<String, Map<String, LiveSessionDto>> = emptyMap(),
    /** By account id. */
    val limits: Map<String, LimitsDto> = emptyMap(),
    /** By Mac. */
    val resources: Map<String, ResourcesDto> = emptyMap(),
    /** By Mac: its load budget and who holds it. */
    val loads: Map<String, LoadDto> = emptyMap(),
    /** By Mac, then session id: its closed agents. */
    val archive: Map<String, Map<String, ArchiveDto>> = emptyMap(),
    /** By topic (`phoneTests`, `heavyBuilds`): what the managers agreed. */
    val agreements: Map<String, AgreementDto> = emptyMap(),
)

/**
 * The board [this] store draws: each topic's items decoded with the protocol's DTOs. An item that does not decode is
 * left out — a newer daemon may write what this app does not know.
 */
fun DeskStore.toBoard(): Board {
    fun <T> topic(name: String, serializer: KSerializer<T>): Map<String, T> =
        items.entries.filter { it.key.topic == name }.mapNotNull { (id, item) ->
            runCatching { id.key to ProtocolJson.decodeFromJsonElement(serializer, item.value) }.getOrNull()
        }.toMap()

    val live = items.entries.filter { it.key.topic == "live" && it.key.macId != null }.mapNotNull { (id, item) ->
        runCatching { Triple(id.macId.orEmpty(), id.key, ProtocolJson.decodeFromJsonElement(LiveSessionDto.serializer(), item.value)) }
            .getOrNull()
    }.groupBy({ it.first }) { it.second to it.third }.mapValues { it.value.toMap() }
    return Board(
        macs = topic("macs", MacDto.serializer()),
        devices = topic("devices", DeviceDto.serializer()),
        assistants = items.entries.filter { it.key.topic == "assistant" }.mapNotNull { (_, item) ->
            runCatching { ProtocolJson.decodeFromJsonElement(AssistantDto.serializer(), item.value) }.getOrNull()
        }.associateBy { it.macId },
        tasks = topic("tasks", TaskDto.serializer()),
        asks = topic("asks", AskDto.serializer()),
        actions = topic("actions", ActionDto.serializer()),
        live = live,
        limits = topic("limits", LimitsDto.serializer()),
        resources = topic("resources", ResourcesDto.serializer()),
        loads = items.entries.filter { it.key.topic == "load" }.mapNotNull { (id, item) ->
            runCatching { (id.macId ?: id.key) to ProtocolJson.decodeFromJsonElement(LoadDto.serializer(), item.value) }
                .getOrNull()
        }.toMap(),
        archive = items.entries.filter { it.key.topic == "archive" && it.key.macId != null }.mapNotNull { (id, item) ->
            runCatching {
                Triple(id.macId.orEmpty(), id.key, ProtocolJson.decodeFromJsonElement(ArchiveDto.serializer(), item.value))
            }.getOrNull()
        }.groupBy({ it.first }) { it.second to it.third }.mapValues { it.value.toMap() },
        agreements = topic("agreements", AgreementDto.serializer()),
    )
}
