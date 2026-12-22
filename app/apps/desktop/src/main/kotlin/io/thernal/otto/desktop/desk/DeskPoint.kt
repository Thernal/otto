package io.thernal.otto.desktop.desk

import io.thernal.otto.core.protocol.PointChoiceDto

/**
 * The point of an agent's chat, where every way in lands: its [title], under it [text] or a [code] block, and the
 * [choices] that rise above the input. A failure and a result carry their answers as [keys] under the title instead.
 */
data class DeskPoint(
    val kind: DeskPointKind,
    val title: String,
    val text: String? = null,
    val code: String? = null,
    val choices: List<PointChoiceDto> = emptyList(),
    val keys: List<String> = emptyList(),
) {
    /** What tells one point from the next, so a choice picked on one is not kept for another. */
    val id: String get() = "$kind|$title|${choices.joinToString { it.label }}"
}
