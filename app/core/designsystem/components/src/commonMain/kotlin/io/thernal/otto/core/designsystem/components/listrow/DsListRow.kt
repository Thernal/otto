package io.thernal.otto.core.designsystem.components.listrow

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.ShieldAlert
import io.thernal.otto.core.designsystem.components.icon.DsIcon
import io.thernal.otto.core.designsystem.components.modifier.pressable
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.color.DsHue
import io.thernal.otto.core.designsystem.foundation.color.account
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/**
 * Material's list item: a leading avatar with [leadIcon] — in the task colour [leadHue] when the row is about a task,
 * else in the colour of the account at [leadAccount], when it is one's — a [title], a [text] under it that runs to two lines, and a short [end] (a time). Rows of a list are
 * divided by a hairline: every row after the first [hasRuleAbove]. With [onClick] the whole row is pressed.
 */
@Composable
fun DsListRow(
    title: String,
    text: AnnotatedString,
    leadIcon: ImageVector,
    modifier: Modifier = Modifier,
    leadAccount: Int? = null,
    leadHue: DsHue? = null,
    end: String? = null,
    hasRuleAbove: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val colors = DsTheme.colors
    val typography = DsTheme.typography
    val space = DsTheme.space
    val rule = DsTheme.borderWidth.hairline
    val ruleColor = colors.border01
    val interactionSource = remember { MutableInteractionSource() }

    Row(
        modifier = modifier
            .then(
                if (onClick != null) {
                    Modifier.pressable(onPress = onClick, interactionSource = interactionSource)
                } else {
                    Modifier
                },
            )
            .drawBehind {
                if (hasRuleAbove) {
                    drawLine(
                        color = ruleColor,
                        start = Offset(x = 0f, y = rule.toPx() / 2),
                        end = Offset(x = size.width, y = rule.toPx() / 2),
                        strokeWidth = rule.toPx(),
                    )
                }
            }
            .defaultMinSize(minHeight = DsTheme.size.key)
            .padding(vertical = space.space8),
        horizontalArrangement = Arrangement.spacedBy(space.space12),
    ) {
        Lead(icon = leadIcon, account = leadAccount, hue = leadHue)
        Column(modifier = Modifier.weight(1f)) {
            DsText(text = title, style = typography.bodyLg)
            DsText(
                text = text,
                style = typography.body,
                color = colors.content02,
                maxLines = TEXT_LINES,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (end != null) {
            DsText(
                text = end,
                modifier = Modifier.padding(top = space.space2),
                style = typography.caption,
                color = colors.content02,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun Lead(
    icon: ImageVector,
    account: Int?,
    hue: DsHue?,
) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .size(DsTheme.size.chip)
            .background(
                color = hue?.container ?: account?.let(DsTheme.colors::account) ?: scheme.secondaryContainer,
                shape = CircleShape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        DsIcon(
            icon = icon,
            contentDescription = null,
            size = DsTheme.size.iconMd,
            tint = when {
                hue != null -> hue.onContainer
                account != null -> scheme.onSurface
                else -> scheme.onSecondaryContainer
            },
        )
    }
}

private const val TEXT_LINES = 2

@DsPreview
@Composable
private fun Preview() {
    val bold = SpanStyle(fontWeight = DsTheme.typography.weights.bold)

    Column {
        DsListRow(
            title = "Otto / mobile",
            text = buildAnnotatedString {
                withStyle(bold) { append("Approval") }
                append(" · personal — wants to run git push origin main.")
            },
            leadIcon = Lucide.ShieldAlert,
            leadAccount = 1,
            end = "now",
            onClick = {},
        )
        DsListRow(
            title = "Jotter / design",
            text = buildAnnotatedString {
                withStyle(bold) { append("Done") }
                append(" · client — Round 24 applied, snapshot s0031 taken. Ready for the walk, then the review.")
            },
            leadIcon = Lucide.Check,
            leadAccount = 2,
            end = "38 min",
            hasRuleAbove = true,
        )
        DsListRow(
            title = "knowledge",
            text = AnnotatedString("No account: the lead keeps the page's colour."),
            leadIcon = Lucide.Check,
            hasRuleAbove = true,
        )
    }
}
