package io.thernal.otto.core.designsystem.components.ask

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewParameter
import io.thernal.otto.core.designsystem.components.ask.preview.DsAskCardPreview
import io.thernal.otto.core.designsystem.components.ask.preview.DsAskCardPreviewProvider
import io.thernal.otto.core.designsystem.components.modifier.pressable
import io.thernal.otto.core.designsystem.components.tag.DsTag
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.components.text.rememberChWidth
import io.thernal.otto.core.designsystem.foundation.color.DsHue
import io.thernal.otto.core.designsystem.foundation.color.hue
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.dimension.withFontScale
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/**
 * A waiting ask as a row of the desktop's queue, 48 dp high: the task's tag, the [title] in one line, the [age].
 * Pressing it brings the ask to the card; [onClickLabel] says that.
 */
@Composable
fun DsAskRow(
    task: String,
    hue: DsHue?,
    title: String,
    age: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onClickLabel: String? = null,
) {
    val typography = DsTheme.typography
    val interactionSource = remember { MutableInteractionSource() }
    val ageWidth = rememberChWidth(style = typography.captionNum, count = DsTheme.frame.ageChars)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(DsTheme.frame.key.withFontScale())
            .clip(DsTheme.rounding.radiusSm)
            .pressable(onPress = onClick, interactionSource = interactionSource, label = onClickLabel)
            .padding(horizontal = DsTheme.space.space12),
        horizontalArrangement = Arrangement.spacedBy(DsTheme.space.space8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DsTag(text = task, hue = hue)
        DsText(
            text = title,
            modifier = Modifier.weight(1f),
            style = typography.label.copy(fontWeight = typography.weights.medium),
            color = DsTheme.colors.content01,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        DsText(
            text = age,
            modifier = Modifier.widthIn(min = ageWidth),
            style = typography.captionNum,
            color = DsTheme.colors.content02,
            textAlign = TextAlign.End,
            maxLines = 1,
        )
    }
}

@DsPreview
@Composable
private fun Preview(@PreviewParameter(DsAskCardPreviewProvider::class) sample: DsAskCardPreview) {
    DsAskRow(
        task = sample.task,
        hue = sample.huePlace?.let { place -> DsTheme.colors.hue(place) },
        title = sample.title,
        age = sample.age,
        onClick = {},
    )
}
