package io.thernal.otto.features.otto.impl.presentation.view.otto.action.mapper

import io.thernal.otto.features.otto.impl.presentation.view.otto.action.model.OttoActionArgItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.action.model.OttoActionBlockItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.action.model.OttoActionInputItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.action.model.OttoActionItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.action.model.OttoActionOutcomeItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.action.model.OttoActionPhase
import io.thernal.otto.features.otto.impl.presentation.view.otto.action.model.OttoActionRunItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.action.model.OttoActionScriptItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.action.model.OttoActionTrustItem
import io.thernal.otto.features.otto.impl.domain.model.OTTO_ACTION_TEXT_LIMIT
import io.thernal.otto.features.otto.impl.domain.model.OttoAction
import io.thernal.otto.features.otto.impl.domain.model.OttoActionArg
import io.thernal.otto.features.otto.impl.domain.model.OttoActionBlock
import io.thernal.otto.features.otto.impl.domain.model.OttoActionInput
import io.thernal.otto.features.otto.impl.domain.model.OttoActionInputKind
import io.thernal.otto.features.otto.impl.domain.model.OttoActionOutcome
import io.thernal.otto.features.otto.impl.domain.model.OttoActionRun
import io.thernal.otto.features.otto.impl.domain.model.OttoActionState
import io.thernal.otto.features.otto.impl.domain.model.OttoActionTrust
import io.thernal.otto.features.otto.impl.domain.model.stateAt
import kotlinx.collections.immutable.toImmutableList

/**
 * [now] decides whether an open card has run out of time; [isRunAvailable]: this phone can run cards;
 * [isScreenLockSet]: it has a secure lock screen.
 */
internal fun OttoAction.toOttoActionItem(
    now: Long,
    isRunAvailable: Boolean,
    isScreenLockSet: Boolean,
): OttoActionItem {
    val phase = stateAt(now).toOttoActionPhase()
    val left = if (phase == OttoActionPhase.Open) {
        minutesLeft(now = now)
    } else {
        0
    }
    return OttoActionItem(
        id = id,
        taskId = taskId,
        title = title,
        mac = mac,
        purpose = purpose,
        phase = phase,
        minutesLeft = left,
        run = run.toOttoActionRunItem(inputs = inputs),
        inputs = inputs.map { input -> input.toOttoActionInputItem() }.toImmutableList(),
        isDigestMatching = digest == computedDigest,
        trust = trust.toOttoActionTrustItem(),
        kid = kid,
        isRunAvailable = isRunAvailable,
        isScreenLockSet = isScreenLockSet,
        exitCode = result?.exitCode,
        output = result?.output,
        error = result?.error,
    )
}

internal fun OttoActionOutcome.toOttoActionOutcomeItem(): OttoActionOutcomeItem {
    return when (this) {
        OttoActionOutcome.Taken -> OttoActionOutcomeItem.Taken
        is OttoActionOutcome.Refused -> OttoActionOutcomeItem.Refused(error = error)
        is OttoActionOutcome.Blocked -> OttoActionOutcomeItem.Blocked(reason = reason.toOttoActionBlockItem())
        OttoActionOutcome.Unanswered -> OttoActionOutcomeItem.Unanswered
    }
}

internal fun OttoActionBlock.toOttoActionBlockItem(): OttoActionBlockItem {
    return when (this) {
        OttoActionBlock.Closed -> OttoActionBlockItem.Closed
        OttoActionBlock.Expired -> OttoActionBlockItem.Expired
        OttoActionBlock.Unverified -> OttoActionBlockItem.Unverified
        OttoActionBlock.DigestMismatch -> OttoActionBlockItem.DigestMismatch
        OttoActionBlock.InvalidInput -> OttoActionBlockItem.InvalidInput
        OttoActionBlock.NoScreenLock -> OttoActionBlockItem.NoScreenLock
    }
}

private fun OttoAction.minutesLeft(now: Long): Int {
    return ((expiresAt - now + MILLIS_PER_MINUTE - 1) / MILLIS_PER_MINUTE).toInt().coerceAtLeast(minimumValue = 1)
}

private fun OttoActionRun.toOttoActionRunItem(inputs: List<OttoActionInput>): OttoActionRunItem {
    val labels = inputs.associate { input -> input.id to input.label }
    return OttoActionRunItem(
        program = program,
        args = args.map { arg ->
            when (arg) {
                is OttoActionArg.Value -> OttoActionArgItem(text = arg.value, isInput = false)
                is OttoActionArg.Input -> OttoActionArgItem(text = labels[arg.id] ?: arg.id, isInput = true)
            }
        }.toImmutableList(),
        cwd = cwd,
        script = script?.let { script -> OttoActionScriptItem(sha256 = script.sha256, text = script.text) },
    )
}

private fun OttoActionInput.toOttoActionInputItem(): OttoActionInputItem {
    return OttoActionInputItem(
        id = id,
        label = label,
        isChoice = kind == OttoActionInputKind.Choice,
        placeholder = placeholder,
        options = options.toImmutableList(),
        limit = OTTO_ACTION_TEXT_LIMIT,
    )
}

private fun OttoActionTrust.toOttoActionTrustItem(): OttoActionTrustItem {
    return when (this) {
        OttoActionTrust.Verified -> OttoActionTrustItem.Verified
        OttoActionTrust.NoPin -> OttoActionTrustItem.NoPin
        OttoActionTrust.OtherKey -> OttoActionTrustItem.OtherKey
        OttoActionTrust.Unsigned -> OttoActionTrustItem.Unsigned
        OttoActionTrust.Forged -> OttoActionTrustItem.Forged
    }
}

private fun OttoActionState.toOttoActionPhase(): OttoActionPhase {
    return when (this) {
        OttoActionState.Open -> OttoActionPhase.Open
        OttoActionState.Running -> OttoActionPhase.Running
        OttoActionState.Done -> OttoActionPhase.Done
        OttoActionState.Failed -> OttoActionPhase.Failed
        OttoActionState.Declined -> OttoActionPhase.Declined
        OttoActionState.Expired -> OttoActionPhase.Expired
    }
}

private const val MILLIS_PER_MINUTE = 60_000L
