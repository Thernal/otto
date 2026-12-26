package io.thernal.otto.features.people.impl.presentation.view.invite.share

import androidx.compose.runtime.Composable

/** Hands a link to the system, which asks the owner whom it goes to. */
internal fun interface LinkSharer {
    fun share(url: String)
}

@Composable
internal expect fun rememberLinkSharer(): LinkSharer
