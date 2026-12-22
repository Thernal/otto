package io.thernal.otto.features.otto.impl.domain.model

/** What runs: [program] with [args] in [cwd]; [script] when the program is a script, its text as the card was made. */
data class OttoActionRun(
    val program: String,
    val args: List<OttoActionArg>,
    val cwd: String,
    val script: OttoActionScript?,
)
