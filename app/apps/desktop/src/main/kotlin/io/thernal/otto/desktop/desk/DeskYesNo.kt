package io.thernal.otto.desktop.desk

/**
 * A question answered by yes or no: the text's last sentence asks, and asks no "what", "which", "how"… nor "this or
 * that" — in English or in Azerbaijani, the languages the owner and Otto speak.
 */
internal fun String.isYesNoQuestion(): Boolean {
    val text = trim().trimEnd('*', '_', ' ')
    if (!text.endsWith('?')) {
        return false
    }
    val start = text.dropLast(1).indexOfLast { char -> char in SentenceEnds } + 1
    val words = text.substring(start).lowercase().split(WordBreak).filter { word -> word.isNotEmpty() }
    return words.isNotEmpty() && words.size <= QUESTION_WORDS_MAX && words.none { word -> word in OpenWords }
}

private const val QUESTION_WORDS_MAX = 40
private val SentenceEnds = setOf('.', '!', '?', '\n')
private val WordBreak = Regex("[^\\p{L}']+")
private val OpenWords = setOf(
    "what", "which", "where", "when", "why", "how", "who", "whom", "whose", "or",
    "nə", "nəyi", "nəyə", "nədən", "nədir", "hansı", "hansını", "hara", "harada", "haraya", "haradan", "niyə",
    "necə", "neçə", "kim", "kimə", "yoxsa", "ya",
)
