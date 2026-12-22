package io.thernal.otto.features.sessions.impl.presentation.view.chat.model

import io.thernal.otto.features.sessions.api.domain.model.Account
import io.thernal.otto.features.sessions.api.domain.model.AccountLimits
import io.thernal.otto.features.sessions.api.domain.model.LiveSession
import io.thernal.otto.features.sessions.api.domain.model.Mac

/** What the computers report that the chat shows of its agent. */
internal data class ChatReport(
    val sessions: List<LiveSession>,
    val accounts: List<Account>,
    val macs: List<Mac>,
    val limits: List<AccountLimits>,
)
