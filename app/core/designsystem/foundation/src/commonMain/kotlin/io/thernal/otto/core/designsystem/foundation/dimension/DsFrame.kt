package io.thernal.otto.core.designsystem.foundation.dimension

import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * The fixed sizes of the dashboard's frame: every zone and row has one, and content changes inside it. A name with
 * the `Desk` suffix is the desktop's value of the one before it. [expanded] is the width from which the desktop
 * layout is used. The `…Share` values are a part of the glyph's side; the `…Chars` are widths in characters, which a
 * component measures in its own font.
 */
@Immutable
data class DsFrame(
    val barTop: Dp = 64.dp,
    val barNav: Dp = 80.dp,
    val navIndicatorWidth: Dp = 64.dp,
    val navIndicatorHeight: Dp = 32.dp,
    val zoneHead: Dp = 48.dp,
    val zoneHeadDesk: Dp = 36.dp,
    val zoneNeeds: Dp = 200.dp,
    val zoneNeedsDesk: Dp = 176.dp,
    val rowWorker: Dp = 60.dp,
    val rowWorkerDesk: Dp = 48.dp,
    val rowFold: Dp = 48.dp,
    val rowFoldDesk: Dp = 40.dp,
    val zoneMachine: Dp = 184.dp,
    val zoneMachineDesk: Dp = 168.dp,
    val tileGauge: Dp = 120.dp,
    val dockOtto: Dp = 120.dp,
    val sideNav: Dp = 216.dp,
    val columnChat: Dp = 384.dp,
    val key: Dp = 48.dp,
    val keyDesk: Dp = 32.dp,
    val glyph: Dp = 24.dp,
    val glyphSmall: Dp = 18.dp,
    val tag: Dp = 24.dp,
    val askTop: Dp = 32.dp,
    val expanded: Dp = 840.dp,
    val rowAgent: Dp = 80.dp,
    val rowAgentDesk: Dp = 64.dp,
    val rowRepo: Dp = 48.dp,
    val rowRepoDesk: Dp = 32.dp,
    val treeStep: Dp = 32.dp,
    val treeStepDesk: Dp = 24.dp,
    val treePad: Dp = 8.dp,
    val treePadDesk: Dp = 4.dp,
    val meter: Dp = 4.dp,
    val meterWide: Dp = 8.dp,
    val meterCap: Dp = 2.dp,
    val slashCommand: Dp = 80.dp,
    val barNeed: Dp = 60.dp,
    val meterKey: Dp = 32.dp,
    val ringStroke: Dp = 2.dp,
    val glyphDiscShare: Float = 0.62f,
    val glyphIconShare: Float = 0.8f,
    val glyphStrokeHeavy: Float = 2.4f,
    val contextRingShare: Float = 0.17f,
    val tagChars: Int = 14,
    val countChars: Int = 3,
    val ageChars: Int = 4,
    val accountChars: Int = 9,
    val accountCharsWide: Int = 12,
)
