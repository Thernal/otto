package io.thernal.otto.features.people.impl.data.mapper

import io.thernal.otto.features.people.impl.presentation.preview.PreviewRequest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class RequestDigestMapperTest {
    /** The daemon's own test holds the same digest of the same request. */
    @Test
    fun `the digest is the one the computer makes of the same words and values`() {
        val request = PreviewRequest.copy(
            words = "Build the app",
            params = mapOf("notes" to "ə \"quoted\" / 1", "branch" to "main"),
        )

        assertEquals("hfSswCBRRRkcNzLZjLmIsgh_LthHkkeyiyCaI-2z-NI", request.toDigest())
    }

    @Test
    fun `another value is another digest`() {
        val other = PreviewRequest.copy(params = PreviewRequest.params + ("branch" to "release"))

        assertNotEquals(PreviewRequest.toDigest(), other.toDigest())
    }
}
