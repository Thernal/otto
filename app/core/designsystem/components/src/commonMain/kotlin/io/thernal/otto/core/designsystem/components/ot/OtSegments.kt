package io.thernal.otto.core.designsystem.components.ot

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import io.thernal.otto.core.designsystem.foundation.ot.OtSpace
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
import io.thernal.otto.core.designsystem.foundation.ot.OtType

/** One of a few choices that stand side by side. */
data class OtSegment(
    val label: String,
    val icon: ImageVector,
)

/** A few choices side by side, the one [selected] raised: for what has two or three and changes at a tap. */
@Composable
fun OtSegments(
    segments: List<OtSegment>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = OtTheme.colors
    val metrics = OtTheme.metrics
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(color = colors.overlay04, shape = RoundedCornerShape(metrics.radiusLg))
            .padding(OtSpace.s4),
        horizontalArrangement = Arrangement.spacedBy(OtSpace.s4),
    ) {
        segments.forEachIndexed { index, segment ->
            val isSelected = index == selected
            val shape = RoundedCornerShape(metrics.radiusMd)
            val content = if (isSelected) {
                colors.content01
            } else {
                colors.content05
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(metrics.control)
                    .clip(shape)
                    .background(
                        if (isSelected) {
                            colors.background05
                        } else {
                            Color.Transparent
                        },
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.RadioButton,
                        onClick = { onSelect(index) },
                    )
                    .semantics { this.selected = isSelected },
                horizontalArrangement = Arrangement.spacedBy(
                    space = OtSpace.s8,
                    alignment = Alignment.CenterHorizontally,
                ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OtIcon(icon = segment.icon, tint = content)
                OtText(
                    text = segment.label,
                    style = OtTheme.type.body.copy(color = content, fontWeight = OtType.Medium),
                )
            }
        }
    }
}
