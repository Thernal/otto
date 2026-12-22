package io.thernal.otto.core.protocol

import kotlinx.serialization.json.Json

/**
 * The JSON of the protocol (`~/Desktop/Projects/Otto/docs/protocol`): optional fields are left out rather
 * than written as `null`, and a field this version does not know is skipped, so a newer daemon does not
 * break an older app.
 */
val ProtocolJson: Json = Json {
    explicitNulls = false
    ignoreUnknownKeys = true
}
