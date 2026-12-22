package io.thernal.otto.core.storage.api.data

/** How speech reaches Otto: [Dictation] is written down on this device, [Recording] is sent and written down on a computer. */
enum class SoundInput { Dictation, Recording }

/**
 * The owner's sound choices on this device: [input], the [language] of speech as a BCP 47 tag (`az-AZ`), and the
 * [voice] that reads a message aloud — empty is the computer's own.
 */
data class SoundSettings(
    val input: SoundInput = SoundInput.Dictation,
    val language: String = DEFAULT_LANGUAGE,
    val voice: String = DEFAULT_VOICE,
) {
    companion object {
        const val DEFAULT_LANGUAGE: String = "az-AZ"
        const val DEFAULT_VOICE: String = ""
    }
}
