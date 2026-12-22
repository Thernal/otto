package io.thernal.otto.desktop.remote

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RemoteConfigTest {
    private val file = File.createTempFile("desktop-remote", ".json").apply { deleteOnExit() }

    private fun load(json: String): RemoteConfig? {
        file.writeText(json)
        return RemoteConfig.load(file)
    }

    @Test
    fun `the project is the owner's, whole or not at all`() {
        val config = load("""{"apiKey":"k","databaseUrl":"https://p-default-rtdb.firebaseio.com/","oauthClientId":"c"}""")
        assertEquals("https://p-default-rtdb.firebaseio.com", config?.databaseUrl)
        assertEquals("k", config?.apiKey)
        assertNull(load("""{"oauthClientId":"c","oauthClientSecret":"s"}"""), "no project is built in")
        assertNull(load("""{"apiKey":"k","oauthClientId":"c"}"""))
        assertNull(load("""{"apiKey":"k","databaseUrl":"https://p.firebaseio.com","oauthClientId":" "}"""))
        assertNull(load("not json"))
    }
}
