package io.thernal.otto.features.otto.impl.presentation.view.otto.mapper

import io.thernal.otto.features.otto.impl.domain.model.OttoManager
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoManagerItem
import io.thernal.otto.features.sessions.api.domain.model.Mac
import kotlin.time.Instant
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/**
 * The managers as the sheet lists them: the one the chat is with first, then the reachable ones, those waiting on the
 * owner before the rest; [macs] name each computer and say whether it is online.
 */
internal fun List<OttoManager>.toOttoManagerItems(
    macs: List<Mac>,
    now: Instant,
    timeZone: TimeZone,
): ImmutableList<OttoManagerItem> {
    val today = now.toLocalDateTime(timeZone).date.toEpochDays()
    return map { manager ->
        val mac = macs.firstOrNull { known -> known.id == manager.macId }
        OttoManagerItem(
            macId = manager.macId,
            computer = mac?.name ?: manager.computer,
            lastLine = manager.lastLine?.trim()?.takeIf { line -> line.isNotEmpty() },
            offlineSince = mac?.takeUnless { known -> known.isOnline(now = now) }
                ?.lastSeenAt
                ?.toOttoTime(timeZone = timeZone, today = today),
            waiting = manager.waiting,
            isCurrent = manager.isCurrent,
        )
    }
        .sortedWith(
            compareByDescending<OttoManagerItem> { item -> item.isCurrent }
                .thenByDescending { item -> item.isOnline }
                .thenByDescending { item -> item.waiting }
                .thenBy { item -> item.computer },
        )
        .toImmutableList()
}
