package io.thernal.otto.features.auth.impl.presentation.components

import otto.features.auth.impl.generated.resources.Res
import otto.features.auth.impl.generated.resources.auth_picture_allow
import otto.features.auth.impl.generated.resources.auth_picture_command
import otto.features.auth.impl.generated.resources.auth_picture_count
import otto.features.auth.impl.generated.resources.auth_picture_deny
import otto.features.auth.impl.generated.resources.auth_picture_tag
import otto.features.auth.impl.generated.resources.auth_picture_title
import otto.features.auth.impl.generated.resources.auth_picture_tool
import otto.features.auth.impl.generated.resources.auth_picture_who
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.ShieldAlert
import com.composables.icons.lucide.X
import io.thernal.otto.core.designsystem.components.button.DsButtonEmphasis
import io.thernal.otto.core.designsystem.components.button.DsButtonSize
import io.thernal.otto.core.designsystem.components.button.DsIconButton
import io.thernal.otto.core.designsystem.components.button.emphasis.primary
import io.thernal.otto.core.designsystem.components.button.emphasis.secondary
import io.thernal.otto.core.designsystem.components.button.size.small
import io.thernal.otto.core.designsystem.components.tag.DsTag
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.color.account
import io.thernal.otto.core.designsystem.foundation.theme.DsPastel
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import org.jetbrains.compose.resources.stringResource

/**
 * A hand of three accounts' cards, an approval on top: what a request looks like on the phone. A picture,
 * so it takes no touch and reads as one [description]; the screens differ in the account of the card behind on
 * the left ([backLeftAccount]).
 */
@Composable
internal fun AuthPicture(
    description: String,
    backLeftAccount: Int,
    modifier: Modifier = Modifier,
) {
    val space = DsTheme.space
    val typography = DsTheme.typography
    val metrics = DsTheme.metrics
    val tool = stringResource(Res.string.auth_picture_tool)
    val command = stringResource(Res.string.auth_picture_command)
    val mono = typography.caption.copy(fontFamily = typography.fonts.mono)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clearAndSetSemantics { contentDescription = description }
            .inert()
            .padding(top = space.space16, bottom = space.space24),
        contentAlignment = Alignment.Center,
    ) {
        Box(modifier = Modifier.matchParentSize(), contentAlignment = Alignment.Center) {
            Box(
                modifier = Modifier
                    .offset(x = -space.space20, y = space.space12)
                    .rotate(-metrics.tiltFan)
                    .fanBack(place = backLeftAccount),
            )
        }
        Box(modifier = Modifier.matchParentSize(), contentAlignment = Alignment.Center) {
            Box(
                modifier = Modifier
                    .offset(x = space.space20, y = space.space2)
                    .rotate(metrics.tiltFan)
                    .fanBack(place = BACK_RIGHT_ACCOUNT),
            )
        }
        DsPastel {
            val colors = DsTheme.colors
            val shape = DsTheme.rounding.radiusLg
            val wellShape = DsTheme.rounding.radiusSm

            Column(
                modifier = Modifier
                    .fillMaxWidth(CARD_WIDTH)
                    .rotate(metrics.tiltFan / CARD_TILT_SHARE)
                    .card(
                        color = colors.account(TOP_ACCOUNT),
                        shape = shape,
                    )
                    .padding(
                        start = space.space16,
                        end = space.space16,
                        top = space.space16,
                        bottom = space.space12,
                    ),
                verticalArrangement = Arrangement.spacedBy(space.space8),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(space.space8),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    DsTag(text = stringResource(Res.string.auth_picture_tag), icon = Lucide.ShieldAlert)
                    DsText(
                        text = stringResource(Res.string.auth_picture_who),
                        modifier = Modifier.weight(1f),
                        style = mono,
                        color = colors.content02,
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                DsText(
                    text = stringResource(Res.string.auth_picture_title),
                    style = typography.heading,
                )
                DsText(
                    text = buildAnnotatedString {
                        withStyle(SpanStyle(fontWeight = typography.weights.bold, color = colors.content03)) {
                            append(tool)
                        }
                        append(" ")
                        append(command)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(color = colors.background02, shape = wellShape)
                        .padding(horizontal = space.space12, vertical = space.space8),
                    style = typography.code.merge(
                        fontSize = typography.caption.fontSize,
                        lineHeight = typography.caption.lineHeight,
                    ),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = space.space8),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    DsIconButton(
                        icon = Lucide.X,
                        contentDescription = stringResource(Res.string.auth_picture_deny),
                        onClick = {},
                        emphasis = DsButtonEmphasis.secondary,
                        size = DsButtonSize.small,
                    )
                    DsText(
                        text = stringResource(Res.string.auth_picture_count),
                        style = mono,
                        color = colors.content02,
                    )
                    DsIconButton(
                        icon = Lucide.Check,
                        contentDescription = stringResource(Res.string.auth_picture_allow),
                        onClick = {},
                        emphasis = DsButtonEmphasis.primary,
                        size = DsButtonSize.small,
                    )
                }
            }
        }
    }
}

/** A card of the hand behind the top one, the size of the top one. */
@Composable
private fun Modifier.fanBack(place: Int): Modifier {
    val colors = DsTheme.colors
    return fillMaxWidth(BACK_WIDTH)
        .fillMaxHeight()
        .card(
            color = colors.account(place),
            shape = DsTheme.rounding.radiusLg,
        )
}

@Composable
private fun Modifier.card(
    color: Color,
    shape: Shape,
): Modifier {
    return background(color = color, shape = shape)
}

/** Swallows every touch before the keys inside see it: they are drawn, not pressed. */
private fun Modifier.inert(): Modifier {
    return pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                awaitPointerEvent(PointerEventPass.Initial).changes.forEach { change -> change.consume() }
            }
        }
    }
}

// The fan of the design's first-run screens: the top card at 88% of the width, tilted a quarter of the fan's
// tilt the other way; the two behind it at 84%.
private const val CARD_WIDTH = 0.88f
private const val BACK_WIDTH = 0.84f
private const val CARD_TILT_SHARE = -4f
private const val TOP_ACCOUNT = 1
private const val BACK_RIGHT_ACCOUNT = 2

private const val PREVIEW_BACK_LEFT_ACCOUNT = 3

@DsPreview
@Composable
private fun Preview() {
    AuthPicture(description = "", backLeftAccount = PREVIEW_BACK_LEFT_ACCOUNT)
}
