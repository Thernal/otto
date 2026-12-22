package io.thernal.otto.features.settings.impl.domain.parser

import io.thernal.otto.features.settings.impl.domain.model.DesktopLink
import io.thernal.otto.features.settings.impl.domain.model.DesktopLinkReading
import kotlin.test.Test
import kotlin.test.assertEquals

class DesktopLinkParserTest {
    @Test
    fun `a full link is read with its fields`() {
        val reading = DesktopLinkParser.read(link(), NOW)

        assertEquals(DesktopLinkReading.Valid(DesktopLink("desk-1", KEY, "Studio")), reading)
    }

    @Test
    fun `a percent-encoded key keeps its plus and slash and a name keeps its spaces`() {
        val reading = DesktopLinkParser.read(link(key = KEY_ENCODED, name = "Quiet%20Heron"), NOW)

        assertEquals(DesktopLinkReading.Valid(DesktopLink("desk-1", KEY_PLAIN, "Quiet Heron")), reading)
    }

    @Test
    fun `a link with no expiry is never stale`() {
        val reading = DesktopLinkParser.read("otto://add?device=desk-1&key=$KEY&name=Studio&platform=desktop", NOW)

        assertEquals(DesktopLinkReading.Valid(DesktopLink("desk-1", KEY, "Studio")), reading)
    }

    @Test
    fun `a link past its expiry is stale`() {
        assertEquals(DesktopLinkReading.Stale, DesktopLinkParser.read(link(exp = NOW - 1), NOW))
        assertEquals(
            DesktopLinkReading.Valid(DesktopLink("desk-1", KEY, "Studio")),
            DesktopLinkParser.read(link(exp = NOW), NOW),
        )
    }

    @Test
    fun `a text that is not an add link is malformed`() {
        assertEquals(DesktopLinkReading.Malformed, DesktopLinkParser.read("otto://pair?code=abc", NOW))
        assertEquals(DesktopLinkReading.Malformed, DesktopLinkParser.read("hello", NOW))
    }

    @Test
    fun `a field the daemon would refuse makes the link malformed`() {
        listOf(
            link(device = ""),
            link(device = "a/b"),
            link(device = "x".repeat(65)),
            link(key = "short"),
            link(key = "not base64 !".repeat(10)),
            link(name = ""),
            link(name = "a".repeat(41)),
            link(platform = "phone"),
            link(exp = null, rawExp = "soon"),
            link(name = "bad%zz"),
            "${link()}&name=Twice",
        ).forEach { text -> assertEquals(DesktopLinkReading.Malformed, DesktopLinkParser.read(text, NOW), text) }
    }

    private fun link(
        device: String = "desk-1",
        key: String = KEY,
        name: String = "Studio",
        platform: String = "desktop",
        exp: Long? = NOW + 60_000,
        rawExp: String? = null,
    ): String {
        val expiry = rawExp ?: exp?.toString()
        return "otto://add?device=$device&key=$key&name=$name&platform=$platform" +
            expiry?.let { "&exp=$it" }.orEmpty()
    }
}

private const val NOW = 1_793_000_000_000L

// 124 characters like an SPKI P-256 key, no padding trouble.
private const val KEY =
    "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEnVQ9Zl3r1bYkq6Xw2c5mQeWq" +
        "S8aTn0Lh4u7yJdKp1NfRz3GcVxBo9tUiAhEsMjYlOwXk2Pq7DvFr6Cg=="

private const val KEY_PLAIN =
    "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAE+VQ9Zl3r1bYkq6Xw2c5mQeWq" +
        "S8aTn0Lh4u7yJdKp1NfRz3GcVxBo9tUiAhEsMjYlOwXk2Pq7DvFr6/g="
private const val KEY_ENCODED =
    "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAE%2BVQ9Zl3r1bYkq6Xw2c5mQe" +
        "WqS8aTn0Lh4u7yJdKp1NfRz3GcVxBo9tUiAhEsMjYlOwXk2Pq7DvFr6%2Fg%3D"
