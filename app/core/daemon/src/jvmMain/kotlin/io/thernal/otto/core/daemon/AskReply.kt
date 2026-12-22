package io.thernal.otto.core.daemon

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** What the owner answers an ask with: one of its options, a free text, or one answer per question. */
sealed interface AskReply {
    /** The `answer` of the daemon's `answer` op. */
    fun toJson(): JsonObject

    /** A permission's or a choice's option, by its id. */
    data class Option(val optionId: String) : AskReply {
        override fun toJson(): JsonObject = buildJsonObject { put(key = "optionId", value = optionId) }
    }

    /** A free text. */
    data class Text(val text: String) : AskReply {
        override fun toJson(): JsonObject = buildJsonObject { put(key = "text", value = text) }
    }

    /** A question ask's answers, in the questions' order. */
    data class Answers(val answers: List<String>) : AskReply {
        override fun toJson(): JsonObject =
            buildJsonObject { put(key = "answers", element = JsonArray(answers.map(::JsonPrimitive))) }
    }
}
