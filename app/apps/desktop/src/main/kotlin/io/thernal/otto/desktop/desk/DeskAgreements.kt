package io.thernal.otto.desktop.desk

/** What the managers agreed, on Load: where phone tests and heavy builds run, and the computers to choose from. */
data class DeskAgreements(
    val phoneTests: DeskAgreement = DeskAgreement(),
    val heavyBuilds: DeskAgreement = DeskAgreement(),
    val computers: List<DeskAgreementChoice> = emptyList(),
)
