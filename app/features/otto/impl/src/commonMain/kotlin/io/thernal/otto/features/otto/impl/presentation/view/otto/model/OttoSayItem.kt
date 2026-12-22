package io.thernal.otto.features.otto.impl.presentation.view.otto.model

import androidx.compose.runtime.Immutable
import io.thernal.otto.features.otto.impl.domain.model.OttoGlyph
import kotlinx.collections.immutable.ImmutableList

/** A message as a title with its description: [glyph] before the title, else [icon]; [body] folded unless [isOpen]. */
@Immutable
data class OttoSayItem(
    val title: String,
    val body: String?,
    val glyph: OttoGlyph?,
    val icon: OttoSayIcon,
    val isOpen: Boolean,
    val link: OttoSayLinkItem?,
    val keys: ImmutableList<OttoSayKeyItem>,
)
