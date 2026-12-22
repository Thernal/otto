package io.thernal.otto.features.sessions.impl.presentation.view.chat.mapper

import io.thernal.otto.features.sessions.api.domain.model.AccountLimits
import io.thernal.otto.features.sessions.api.domain.model.Mac
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatAccount
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList

/** The computer's accounts but [own], the one with the most left first. */
internal fun Mac.toOtherAccounts(
    own: String,
    limits: List<AccountLimits>,
): ImmutableList<ChatAccount> {
    return aliases
        .filterKeys { alias -> alias != own }
        .map { (alias, accountId) ->
            val account = limits.firstOrNull { account -> account.accountId == accountId }
            ChatAccount(
                name = alias,
                used = listOfNotNull(
                    account?.fiveHour,
                    account?.sevenDay,
                ).maxOfOrNull { window -> window.usedPercentage },
            )
        }
        .sortedWith(compareBy({ account -> account.used ?: 0 }, { account -> account.name }))
        .toImmutableList()
}
