package io.thernal.otto.core.designsystem.components.card

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.semantics.Role
import io.thernal.otto.core.designsystem.components.modifier.pressable
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/**
 * Material's filled card: a container tone, no shadow, [content] in a column. With [onClick] the whole card is
 * pressed. With an [edge] colour a thin mark of it runs down the card's start side — what it stands for is written in
 * the card.
 */
@Composable
fun DsCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    edge: Color? = null,
    verticalArrangement: Arrangement.Vertical = Arrangement.spacedBy(DsTheme.space.space8),
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = DsTheme.rounding.radiusMd
    val interactionSource = remember { MutableInteractionSource() }
    val edgeWidth = DsTheme.borderWidth.edge

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(color = DsTheme.colors.background02, shape = shape)
            .then(
                if (edge != null) {
                    Modifier.drawBehind {
                        val width = edgeWidth.toPx()
                        val x = if (layoutDirection == LayoutDirection.Rtl) {
                            size.width - width
                        } else {
                            0f
                        }
                        drawRect(
                            color = edge,
                            topLeft = Offset(x = x, y = 0f),
                            size = Size(width = width, height = size.height),
                        )
                    }
                } else {
                    Modifier
                },
            )
            .then(
                if (onClick != null) {
                    Modifier.pressable(onPress = onClick, interactionSource = interactionSource, role = Role.Button)
                } else {
                    Modifier
                },
            )
            .padding(DsTheme.space.space12),
        verticalArrangement = verticalArrangement,
        content = content,
    )
}

@DsPreview
@Composable
private fun Preview() {
    DsCard(onClick = {}, edge = DsTheme.colors.hues.first().accent) {
        DsText(text = "Release Shopfront 2.4", style = DsTheme.typography.label)
        DsText(text = "Built and tested", style = DsTheme.typography.caption, color = DsTheme.colors.content02)
    }
}
