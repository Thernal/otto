package io.thernal.otto.features.home.impl.presentation.view.waiting.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import com.composables.icons.lucide.FileText
import com.composables.icons.lucide.Lucide
import io.thernal.otto.core.designsystem.components.ot.OtRow
import io.thernal.otto.core.designsystem.foundation.ot.OtSpace
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.features.home.impl.presentation.components.agoText
import io.thernal.otto.features.home.impl.presentation.model.Ago
import io.thernal.otto.features.home.impl.presentation.model.AgoUnit
import io.thernal.otto.features.home.impl.presentation.view.waiting.model.WaitingFile

/** A file an agent handed over: a tap opens it, and it waits no more. */
@Composable
internal fun WaitingFileRow(
    file: WaitingFile,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OtRow(
        title = file.name,
        onClick = onOpen,
        lead = {
            Image(
                imageVector = Lucide.FileText,
                contentDescription = null,
                modifier = Modifier.size(OtSpace.s16),
                colorFilter = ColorFilter.tint(OtTheme.colors.content04),
            )
        },
        line = file.title,
        time = agoText(file.ago),
        isMedium = true,
        modifier = modifier.padding(horizontal = OtSpace.s4),
    )
}

@DsPreview
@Composable
private fun Preview() {
    WaitingFileRow(
        file = WaitingFile(
            fileId = "1",
            name = "report.md",
            title = "What the tests found",
            ago = Ago(count = 3, unit = AgoUnit.Minutes),
        ),
        onOpen = {},
    )
}
