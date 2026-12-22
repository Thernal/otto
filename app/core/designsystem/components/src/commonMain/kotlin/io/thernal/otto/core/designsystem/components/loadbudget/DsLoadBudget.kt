package io.thernal.otto.core.designsystem.components.loadbudget

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import io.thernal.otto.core.designsystem.components.loadmeter.DsLoadMeter
import io.thernal.otto.core.designsystem.components.loadmeter.DsLoadSegment
import io.thernal.otto.core.designsystem.components.loadmeter.DsLoadWeight
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.color.loadHeavy
import io.thernal.otto.core.designsystem.foundation.color.loadLight
import io.thernal.otto.core.designsystem.foundation.color.loadNormal
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/**
 * The load budget drawn large: [used] "of 8" ([ofBudget]) and its [status] over the wide meter, and the weights'
 * [legend] under it. Over the budget the number and the status take the heavy hue.
 */
@Composable
fun DsLoadBudget(
    used: Int,
    budget: Int,
    ofBudget: String,
    status: String,
    segments: ImmutableList<DsLoadSegment>,
    legend: DsLoadLegend,
    contentDescription: String,
    modifier: Modifier = Modifier,
) {
    val colors = DsTheme.colors
    val typography = DsTheme.typography
    val space = DsTheme.space
    val isOver = used > budget

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(color = colors.background02, shape = DsTheme.rounding.radiusMd)
            .padding(space.space16),
        verticalArrangement = Arrangement.spacedBy(space.space12),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(space.space4)) {
            DsText(
                text = used.toString(),
                modifier = Modifier.alignByBaseline(),
                style = typography.title,
                color = if (isOver) {
                    colors.loadHeavy
                } else {
                    colors.content01
                },
            )
            DsText(
                text = ofBudget,
                modifier = Modifier
                    .alignByBaseline()
                    .weight(1f),
                style = typography.label,
                color = colors.content02,
            )
            DsText(
                text = status,
                modifier = Modifier.alignByBaseline(),
                style = typography.label,
                color = if (isOver) {
                    colors.loadHeavy
                } else {
                    colors.content02
                },
            )
        }
        DsLoadMeter(segments = segments, budget = budget, contentDescription = contentDescription, isWide = true)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(space.space16)) {
            Key(color = colors.loadLight, label = legend.light)
            Key(color = colors.loadNormal, label = legend.normal)
            Key(color = colors.loadHeavy, label = legend.heavy)
        }
    }
}

@Composable
private fun Key(
    color: Color,
    label: String,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(DsTheme.space.space6),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(DsTheme.space.space8)
                .background(color = color, shape = DsTheme.rounding.radiusPill),
        )
        DsText(text = label, style = DsTheme.typography.caption, color = DsTheme.colors.content02)
    }
}

@DsPreview
@Composable
private fun Preview() {
    DsLoadBudget(
        used = 6,
        budget = 8,
        ofBudget = "of 8",
        status = "budget",
        segments = persistentListOf(
            DsLoadSegment(points = 3, weight = DsLoadWeight.Heavy),
            DsLoadSegment(points = 2, weight = DsLoadWeight.Normal),
            DsLoadSegment(points = 1, weight = DsLoadWeight.Light),
        ),
        legend = DsLoadLegend(light = "light 1", normal = "normal 2", heavy = "heavy 3"),
        contentDescription = "Load 6 of 8",
    )
}
