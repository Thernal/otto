package io.thernal.otto.core.protocol

import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * Every fixture of the protocol (`fixtures/`, refreshed from the docs repo by `syncProtocolFixtures`) is decoded
 * into the type for its directory, encoded again and compared with the file: a field a type lacks, renames or
 * drops fails, and so does a directory with no type. The daemon runs the same check on the same files.
 */
class ProtocolFixturesTest {
    private val strict = Json(ProtocolJson) { ignoreUnknownKeys = false }

    private val serializers: Map<String, KSerializer<*>> = mapOf(
        "macs" to MacDto.serializer(),
        "pairing" to PairingDto.serializer(),
        "pairing-claim" to PairingClaimDto.serializer(),
        "devices" to DeviceDto.serializer(),
        "inbox" to InboxMessageDto.serializer(),
        "live" to LiveSessionDto.serializer(),
        "limits" to LimitsDto.serializer(),
        "resources" to ResourcesDto.serializer(),
        "asks" to AskDto.serializer(),
        "ask-answer" to AskAnswerDto.serializer(),
        "commands" to CommandDto.serializer(),
        "audio" to AudioDto.serializer(),
        "results" to CommandResultDto.serializer(),
        "push" to PushDto.serializer(),
        "assistant" to AssistantDto.serializer(),
        "tasks" to TaskDto.serializer(),
        "files" to FileDto.serializer(),
        "relay" to RelayDto.serializer(),
        "load" to LoadDto.serializer(),
        "archive" to ArchiveDto.serializer(),
        "events" to EventDto.serializer(),
        "screens" to ScreenDto.serializer(),
        "agreements" to AgreementDto.serializer(),
        "invitations" to InvitationDto.serializer(),
        "people" to PersonDto.serializer(),
        "guest-requests" to GuestRequestDto.serializer(),
        "requests" to RequestDto.serializer(),
        "guest-answers" to GuestAnswerDto.serializer(),
    )

    @Test
    fun everyFixtureRoundTrips() {
        val fixtures = File(System.getProperty("protocol.fixtures") ?: fail("protocol.fixtures is not set"))
        val directories = fixtures.listFiles(File::isDirectory).orEmpty().sortedBy(File::getName)
        val failures = mutableListOf<String>()
        var count = 0
        for (directory in directories) {
            val serializer = serializers[directory.name]
            if (serializer == null) {
                failures += "${directory.name}/: no type for this node"
                continue
            }
            for (file in directory.listFiles().orEmpty().sortedBy(File::getName)) {
                count++
                runCatching { roundTrip(serializer, strict.parseToJsonElement(file.readText())) }
                    .exceptionOrNull()
                    ?.let { failures += "${directory.name}/${file.name}: ${it.message ?: it}" }
            }
        }
        assertTrue(count > 0, "no fixtures in $fixtures")
        assertTrue(failures.isEmpty(), "fixtures that do not round-trip:\n" + failures.joinToString("\n"))
    }

    @Suppress("UNCHECKED_CAST")
    private fun roundTrip(
        serializer: KSerializer<*>,
        expected: JsonElement,
    ) {
        val typed = serializer as KSerializer<Any?>
        val actual = strict.encodeToJsonElement(typed, strict.decodeFromJsonElement(typed, expected))
        check(actual.byValue() == expected.byValue()) { "encoded back as $actual" }
    }

    /** The same tree with every number as its value: a fixture writes `32` where a double encodes as `32.0`. */
    private fun JsonElement.byValue(): Any? {
        return when (this) {
            is JsonObject -> mapValues { (_, value) -> value.byValue() }

            is JsonArray -> map { value -> value.byValue() }

            JsonNull -> null

            is JsonPrimitive -> {
                val number = if (isString) {
                    null
                } else {
                    content.toBigDecimalOrNull()
                }
                number?.stripTrailingZeros() ?: content
            }
        }
    }
}
