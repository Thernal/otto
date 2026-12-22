package io.thernal.otto.core.designsystem.components.modelmark

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Terminal
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.dimension.withFontScale
import io.thernal.otto.core.designsystem.foundation.theme.DsAccentsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/** An agent's model as one [letter] in a small square; [description] is its whole word, for a screen reader. */
@Composable
fun DsModelMark(
    letter: String,
    description: String,
    modifier: Modifier = Modifier,
) {
    val typography = DsTheme.typography
    val colors = DsTheme.colors

    Box(
        modifier = modifier
            .size(DsTheme.size.modelMark.withFontScale())
            .background(color = colors.background03, shape = RoundedCornerShape(DsTheme.space.space4))
            .clearAndSetSemantics {
                role = Role.Image
                contentDescription = description
            },
        contentAlignment = Alignment.Center,
    ) {
        DsText(
            text = letter,
            style = typography.micro.copy(fontWeight = typography.weights.bold),
            color = colors.content02,
            maxLines = 1,
        )
    }
}

@DsAccentsPreview
@Composable
private fun Preview() {
    Row(horizontalArrangement = Arrangement.spacedBy(DsTheme.space.space6)) {
        DsModelMark(letter = "O", description = "Opus")
        DsModelMark(letter = "S", description = "Sonnet")
        DsModelMark(letter = "H", description = "Haiku")
        DsModelSign(icon = Lucide.Terminal, description = "Started in a terminal")
    }
}
