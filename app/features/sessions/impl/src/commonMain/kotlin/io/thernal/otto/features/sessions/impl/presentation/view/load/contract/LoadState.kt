package io.thernal.otto.features.sessions.impl.presentation.view.load.contract

import io.thernal.otto.features.sessions.impl.presentation.view.load.model.LoadAgreementChoice
import io.thernal.otto.features.sessions.impl.presentation.view.load.model.LoadAgreement
import io.thernal.otto.features.sessions.impl.presentation.view.load.model.LoadAccount
import io.thernal.otto.features.sessions.impl.presentation.view.load.model.LoadBudget
import io.thernal.otto.features.sessions.impl.presentation.view.load.model.LoadComputer
import io.thernal.otto.features.sessions.impl.presentation.view.load.model.LoadMemory
import io.thernal.otto.features.sessions.impl.presentation.view.load.model.LoadQueued
import io.thernal.otto.features.sessions.impl.presentation.view.load.model.LoadRowItem
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/**
 * The load of one computer, [chosen] among [choices] — the online ones that report a budget; [budget] is `null` while
 * none does. [computers] names the one shown, [idle] counts its agents holding nothing. Above it, what the managers
 * agreed ([agreements], phone tests then heavy builds), changed among [agreeChoices] through the computer [agreeVia];
 * [agreeProblem] says why the last change was not made.
 */
data class LoadState(
    val chosen: String? = null,
    val choices: ImmutableList<LoadComputer> = persistentListOf(),
    val computers: String = "",
    val budget: LoadBudget? = null,
    val holders: ImmutableList<LoadRowItem> = persistentListOf(),
    val idle: Int = 0,
    val queue: ImmutableList<LoadQueued> = persistentListOf(),
    val accounts: ImmutableList<LoadAccount> = persistentListOf(),
    val memories: ImmutableList<LoadMemory> = persistentListOf(),
    val agreements: ImmutableList<LoadAgreement> = persistentListOf(),
    val agreeChoices: ImmutableList<LoadAgreementChoice> = persistentListOf(),
    val agreeVia: String? = null,
    val agreeProblem: String? = null,
    val isLoaded: Boolean = false,
)
