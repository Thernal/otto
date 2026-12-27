package io.thernal.otto.core.daemon

/**
 * Which of this user's Ottos on the computer an app is for, as the daemon's `OTTO_INSTANCE` says it: the first, whose
 * [id] is `null`, or another one beside it (`2`), with files, preferences and terminals of its own.
 */
data class OttoInstance(val id: String? = null) {
    init {
        // Never taken for the first one: it would act on that one's files.
        require(id == null || ID.matches(id)) { "$VARIABLE is 1 to 12 small letters and digits, not «$id»" } // TODO: Detekt [NullableToStringCall: This call '$id' may return the string "null".]
    }

    /** What its folders are named after: `otto`, or `otto-2`. */
    val ownName: String = id?.let { "otto-$it" } ?: "otto"

    /** What the owner sees: `Otto`, or `Otto 2`. */
    val title: String = id?.let { "Otto $it" } ?: "Otto"

    /** The daemon's folder, as a path from the home. */
    val configFolder: String = ".config/$ownName"

    companion object {
        /** The variable a terminal of this Otto carries, for the `otto` and the hooks run in it. */
        const val VARIABLE = "OTTO_INSTANCE"

        private const val PROPERTY = "otto.instance"
        private val ID = Regex("[a-z0-9]{1,12}")

        /** This app's: what it was packaged for, else what its environment names. */
        val current: OttoInstance = OttoInstance(
            listOf(System.getProperty(PROPERTY), System.getenv(VARIABLE)).firstOrNull { !it.isNullOrEmpty() },
        )
    }
}
