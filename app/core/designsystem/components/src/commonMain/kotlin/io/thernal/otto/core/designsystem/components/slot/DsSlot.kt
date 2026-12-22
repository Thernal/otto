package io.thernal.otto.core.designsystem.components.slot

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Phone
import io.thernal.otto.core.designsystem.components.badge.DsBadge
import io.thernal.otto.core.designsystem.components.density.DsDensity
import io.thernal.otto.core.designsystem.components.icon.DsIcon
import io.thernal.otto.core.designsystem.components.slot.preview.DsSlotPreview
import io.thernal.otto.core.designsystem.components.slot.preview.DsSlotPreviewProvider
import io.thernal.otto.core.designsystem.components.tag.DsTag
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.components.text.rememberChWidth
import io.thernal.otto.core.designsystem.foundation.color.DsHue
import io.thernal.otto.core.designsystem.foundation.color.hue
import io.thernal.otto.core.designsystem.foundation.dimension.withFontScale
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/**
 * A thing the Mac leases out (an emulator, a simulator, the build slot): its [icon] with a neutral badge for how
 * many are [waiting] (hidden at none), its [name], and who holds it — the task's tag ([holder], in [holderHue]) —
 * or [free], the caller's word, and the [age] it has been held, in a 4 ch slot. [description] is what a screen
 * reader says for the whole. At [DsDensity.Desk] it is a 32 dp row: icon, name in 8 ch, holder, age.
 */
@Composable
fun DsSlot(
    icon: ImageVector,
    name: String,
    free: String,
    age: String,
    description: String,
    modifier: Modifier = Modifier,
    holder: String? = null,
    holderHue: DsHue? = null,
    waiting: Int = 0,
    density: DsDensity = DsDensity.Touch,
) {
    val colors = DsTheme.colors
    val typography = DsTheme.typography
    val space = DsTheme.space
    val nameStyle = typography.label.copy(fontWeight = typography.weights.medium)
    val ageWidth = rememberChWidth(style = typography.captionNum, count = DsTheme.frame.ageChars)
    val nameWidth = rememberChWidth(style = nameStyle, count = ROW_NAME_CHARS)
    val semantics = Modifier.clearAndSetSemantics { contentDescription = description }
    val iconWithBadge = @Composable {
        Box {
            DsIcon(icon = icon, contentDescription = null, size = DsTheme.size.iconMd, tint = colors.content02)
            if (waiting > 0) {
                DsBadge(modifier = Modifier.offset(x = BADGE_X, y = BADGE_Y), count = waiting)
            }
        }
    }
    val nameText = @Composable { nameModifier: Modifier ->
        DsText(
            text = name,
            modifier = nameModifier,
            style = nameStyle,
            color = colors.content01,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
    val holderText = @Composable { holderModifier: Modifier ->
        if (holder != null) {
            DsTag(text = holder, modifier = holderModifier, hue = holderHue)
        } else {
            DsText(
                text = free,
                modifier = holderModifier,
                style = typography.caption,
                color = colors.content02,
                maxLines = 1,
            )
        }
    }
    val ageText = @Composable {
        DsText(
            text = age,
            modifier = Modifier.widthIn(min = ageWidth),
            style = typography.captionNum,
            color = colors.content02,
            textAlign = TextAlign.End,
            maxLines = 1,
        )
    }

    if (density == DsDensity.Desk) {
        Row(
            modifier = modifier
                .then(semantics)
                .fillMaxWidth()
                .height(DsTheme.frame.keyDesk.withFontScale())
                .padding(horizontal = space.space8),
            horizontalArrangement = Arrangement.spacedBy(space.space12),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            iconWithBadge()
            nameText(Modifier.width(nameWidth))
            Box(modifier = Modifier.weight(1f)) { holderText(Modifier) }
            ageText()
        }
        return
    }
    Column(
        modifier = modifier
            .then(semantics)
            .background(color = colors.background04, shape = DsTheme.rounding.radiusMd)
            .padding(horizontal = space.space10, vertical = space.space8),
        verticalArrangement = Arrangement.spacedBy(space.space4),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(space.space12),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            iconWithBadge()
            nameText(Modifier.weight(1f))
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(space.space12),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(modifier = Modifier.weight(1f)) { holderText(Modifier) }
            ageText()
        }
    }
}

private const val ROW_NAME_CHARS = 8
private val BADGE_X = 13.2.dp
private val BADGE_Y = (-6).dp

@DsPreview
@Composable
private fun Preview(@PreviewParameter(DsSlotPreviewProvider::class) sample: DsSlotPreview) {
    DsSlot(
        icon = Lucide.Phone,
        name = sample.name,
        free = "free",
        age = sample.age,
        description = sample.name,
        holder = sample.holder,
        holderHue = sample.huePlace?.let { place -> DsTheme.colors.hue(place) },
        waiting = sample.waiting,
        density = sample.density,
    )
}
