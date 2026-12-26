package io.thernal.otto.features.people.impl.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.thernal.otto.core.designsystem.foundation.ot.OtSpace
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme

/** A page with one thing to look at, in the middle of what the bars leave; it scrolls when a small screen needs it. */
@Composable
internal fun ColumnScope.CentredPage(content: @Composable ColumnScope.() -> Unit) {
    BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight)
                .padding(OtSpace.s24),
            verticalArrangement = Arrangement.spacedBy(space = OtSpace.s16, alignment = Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
            content = content,
        )
    }
}

/** A sentence of a [CentredPage]; [isQuiet] is what explains the others. */
@Composable
internal fun CentredText(
    text: String,
    isQuiet: Boolean = false,
) {
    val colors = OtTheme.colors
    val style = if (isQuiet) {
        OtTheme.type.body.copy(color = colors.content05)
    } else {
        OtTheme.type.read.copy(color = colors.content01)
    }
    BasicText(text = text, style = style.copy(textAlign = TextAlign.Center), modifier = Modifier.widthIn(max = 300.dp))
}
