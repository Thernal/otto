package io.thernal.otto.features.otto.impl.presentation.view.otto.mapper

import io.thernal.otto.features.otto.impl.domain.model.OttoSay
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoSayIcon
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoSayItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoSayKeyItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoSayLinkItem
import kotlinx.collections.immutable.toImmutableList

internal fun OttoSay.toOttoSayItem(): OttoSayItem {
    return OttoSayItem(
        title = title,
        body = body?.takeIf { words -> words.isNotBlank() },
        glyph = glyph,
        icon = when (icon) {
            "arrow-right" -> OttoSayIcon.ArrowRight
            "plus" -> OttoSayIcon.Plus
            "message" -> OttoSayIcon.Message
            "terminal" -> OttoSayIcon.Terminal
            "git" -> OttoSayIcon.Git
            "cpu" -> OttoSayIcon.Cpu
            else -> OttoSayIcon.Default
        },
        isOpen = isOpen,
        link = link?.let { link -> OttoSayLinkItem(label = link.label, route = link.route) },
        keys = keys
            .map { key -> OttoSayKeyItem(label = key.label, command = key.command, isPick = key.isPick) }
            .toImmutableList(),
    )
}
