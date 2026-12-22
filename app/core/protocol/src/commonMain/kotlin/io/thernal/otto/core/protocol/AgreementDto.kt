package io.thernal.otto.core.protocol

import kotlinx.serialization.Serializable

/**
 * `/agreements/{topic}`: what the managers agreed — [AGREEMENT_PHONE_TESTS], the computer whose test phone runs phone
 * tests, or [AGREEMENT_HEAVY_BUILDS], the computer heavy builds run on. [on] is a computer's `macId`, or
 * [AGREEMENT_OWN] (heavy builds only: each repo's own computer); [by] is the computer whose manager agreed it.
 * Written by daemons only; the app changes one with the `agreementSet` command.
 */
@Serializable
data class AgreementDto(
    val on: String,
    val by: String,
    val at: Long,
)

/** The topic of where phone tests run. */
const val AGREEMENT_PHONE_TESTS: String = "phoneTests"

/** The topic of where heavy builds run. */
const val AGREEMENT_HEAVY_BUILDS: String = "heavyBuilds"

/** Heavy builds on each repo's own computer. */
const val AGREEMENT_OWN: String = "own"
