package io.thernal.otto.core.protocol

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// The manager's part of `/live` (`protocol/README.md` → The manager). Words a newer daemon may add — an origin, a
// point's kind, a load's source — are kept strings, so they never drop the node.

/** A repo of the vault hub [hub], [name] as a person reads it; [path] is its checkout, `~` for the home folder. */
@Serializable
data class AgentRepoDto(
    val hub: String,
    val name: String,
    val path: String,
)

/**
 * `/live/…/point`: where the agent waits. [kind] is `ask`, `permission`, `screen` or `failure`; [command] is a
 * permission's, [excerpt] a screen's menu or a failure's lines; [escKeys] what Esc sends to a screen.
 */
@Serializable
data class PointDto(
    val kind: String,
    val askId: String? = null,
    val command: String? = null,
    val excerpt: String? = null,
    val choices: List<PointChoiceDto> = emptyList(),
    val escKeys: List<String> = emptyList(),
)

/** One thing to pick at a point; [isPick] marks Otto's; [keys] are what the pick types into a screen. */
@Serializable
data class PointChoiceDto(
    val label: String,
    val sub: String? = null,
    @SerialName("pick")
    val isPick: Boolean = false,
    val keys: List<String> = emptyList(),
)

/** `/live/…/load`: the points the agent holds, a few words why, and `reported` or `estimated`. */
@Serializable
data class AgentLoadDto(
    val points: Int,
    val word: String,
    val src: String,
    val at: Long,
)
