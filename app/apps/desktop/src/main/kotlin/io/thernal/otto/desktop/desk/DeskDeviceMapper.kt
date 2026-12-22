package io.thernal.otto.desktop.desk

import io.thernal.otto.core.protocol.AssistantDto
import io.thernal.otto.core.protocol.AssistantState
import io.thernal.otto.core.protocol.ComputerPlatform
import io.thernal.otto.core.protocol.Platform
import io.thernal.otto.desktop.board.BoardState
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/**
 * The owner's devices at [now]: this computer first, the other computers, then the phones. A computer is heard every 5
 * minutes, so one heard from in the last 11 is online; this one is online while its daemon answers.
 */
fun BoardState.toDeskDevices(now: Instant): List<DeskDevice> {
    val computers = board.macs.map { (id, mac) ->
        val isThis = id == macId
        val age = now - Instant.fromEpochMilliseconds(mac.lastSeenAt)
        val isOnline = if (isThis) isConnected else age < ONLINE
        DeskDevice(
            id = id,
            kind = DeskDeviceKind.Computer,
            name = mac.name,
            detail = listOfNotNull(mac.platform?.label(), mac.host).joinToString(" · "),
            status = if (isOnline) "online" else lastSeen(age),
            isOnline = isOnline,
            mark = listOfNotNull("This computer".takeIf { isThis }, board.assistants[id]?.ottoMark())
                .joinToString(" · ").ifEmpty { null },
            note = mac.testPhone?.let { "Test phone: $it" } ?: "No test phone connected",
            canRename = isThis,
            canRemove = !isThis && !isOnline,
        )
    }.sortedWith(compareByDescending<DeskDevice> { it.mark?.startsWith("This") == true }.thenBy { it.name.lowercase() })
    val phones = board.devices.map { (id, phone) ->
        val age = now - Instant.fromEpochMilliseconds(phone.lastSeenAt)
        val isOnline = age < ONLINE
        DeskDevice(
            id = id,
            kind = DeskDeviceKind.Phone,
            name = phone.name,
            detail = listOfNotNull(phone.platform.label(), phone.model).joinToString(" · "),
            status = if (isOnline) "online" else lastSeen(age),
            isOnline = isOnline,
            canRename = isConnected,
            canRemove = isConnected,
        )
    }.sortedBy { it.name.lowercase() }
    return computers + phones
}

/** The Otto a computer runs: the home Otto, or a local one by its state alone — its chat stays on its computer. */
private fun AssistantDto.ottoMark(): String {
    if (!isLocal) return "Otto runs here"
    val word = when (state) {
        AssistantState.Starting -> "starting"
        AssistantState.Idle -> "idle"
        AssistantState.Working -> "working"
        AssistantState.Waiting -> "waiting at its terminal"
        AssistantState.Stopped -> "stopped"
    }
    return "Local Otto: $word"
}

private fun ComputerPlatform.label(): String = when (this) {
    ComputerPlatform.Macos -> "macOS"
    ComputerPlatform.Linux -> "Linux"
    ComputerPlatform.Windows -> "Windows"
}

private fun Platform.label(): String = when (this) {
    Platform.Android -> "Android"
    Platform.Ios -> "iOS"
    Platform.Desktop -> "Desktop"
}

/** How long ago, in the coarsest unit that is not zero. */
private fun lastSeen(age: Duration): String = when {
    age < 1.hours -> "${age.inWholeMinutes} min ago"
    age < 1.days -> "${age.inWholeHours} h ago"
    else -> "${age.inWholeDays} d ago"
}

private val ONLINE = 11.minutes
