package io.thernal.otto.features.auth.impl.presentation.view.pair.form

/**
 * The pairing code in what was typed or scanned — the bare code or the QR's `otto://pair?code=…&kid=…` — or
 * `null` when it holds none; and the Mac's key id the link carries, which only the QR's link has.
 */
internal object PairCodeValidator {
    fun codeOf(input: String): String? {
        val text = input.trim()
        val code = if (text.startsWith(LINK)) {
            text.parameter(name = CODE_PARAMETER)
        } else {
            text
        }
        return code?.takeIf(CodePattern::matches)
    }

    /** Whether [input] is a desktop's `otto://add?…` link or a person's `otto://join?…`, which pair nothing. */
    fun isAddLink(input: String): Boolean {
        val text = input.trim()
        return text.startsWith(ADD_LINK) || text.startsWith(JOIN_LINK)
    }

    fun kidOf(input: String): String? {
        val text = input.trim()
        if (!text.startsWith(LINK)) {
            return null
        }
        return text.parameter(name = KID_PARAMETER)?.takeIf(KidPattern::matches)
    }

    private fun String.parameter(name: String): String? {
        return removePrefix(LINK)
            .split(QUERY_SEPARATOR)
            .firstOrNull { parameter -> parameter.startsWith(name) }
            ?.removePrefix(name)
    }
}

private const val LINK = "otto://pair?"
private const val ADD_LINK = "otto://add?"
private const val JOIN_LINK = "otto://join?"
private const val QUERY_SEPARATOR = "&"
private const val CODE_PARAMETER = "code="
private const val KID_PARAMETER = "kid="

// 16 random bytes in base64url without padding: the protocol's pairing code.
private val CodePattern = Regex("[A-Za-z0-9_-]{22}")

// 16 bytes of a SHA-256 in base64url without padding: the protocol's `kid`.
private val KidPattern = Regex("[A-Za-z0-9_-]{22}")
