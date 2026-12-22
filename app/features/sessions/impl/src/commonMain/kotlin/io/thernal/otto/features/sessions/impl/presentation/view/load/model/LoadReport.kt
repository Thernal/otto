package io.thernal.otto.features.sessions.impl.presentation.view.load.model

import io.thernal.otto.features.sessions.impl.domain.model.Agreement
import io.thernal.otto.features.sessions.api.domain.model.Account
import io.thernal.otto.features.sessions.api.domain.model.AccountLimits
import io.thernal.otto.features.sessions.api.domain.model.LiveSession
import io.thernal.otto.features.sessions.api.domain.model.Mac
import io.thernal.otto.features.sessions.api.domain.model.MachineLoad

/** What the computers report. */
data class LoadReport(
    val sessions: List<LiveSession>,
    val macs: List<Mac>,
    val accounts: List<Account>,
    val limits: List<AccountLimits>,
    val loads: List<MachineLoad>,
    val agreements: List<Agreement> = emptyList(),
)
