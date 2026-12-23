package io.thernal.otto.features.otto.impl.presentation.view.otto.file.components

import com.composables.icons.lucide.FileImage
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import com.composables.icons.lucide.File
import com.composables.icons.lucide.FileText
import com.composables.icons.lucide.Lucide
import io.thernal.otto.core.designsystem.components.ot.OtRow
import io.thernal.otto.core.designsystem.foundation.ot.OtSpace
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.features.otto.impl.presentation.view.otto.file.model.OttoFileItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.file.model.OttoFileKind
import io.thernal.otto.features.otto.impl.presentation.view.otto.file.model.OttoFilePhase
import io.thernal.otto.features.otto.impl.presentation.view.otto.mapper.label
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import otto.features.otto.impl.generated.resources.Res
import otto.features.otto.impl.generated.resources.otto_file_downloading
import otto.features.otto.impl.generated.resources.otto_file_failed
import otto.features.otto.impl.generated.resources.otto_file_gone
import otto.features.otto.impl.generated.resources.otto_file_gone_no_path
import otto.features.otto.impl.generated.resources.otto_file_kind_image
import otto.features.otto.impl.generated.resources.otto_file_kind_markdown
import otto.features.otto.impl.generated.resources.otto_file_kind_other
import otto.features.otto.impl.generated.resources.otto_file_kind_pdf
import otto.features.otto.impl.generated.resources.otto_file_kind_text

/**
 * A file an agent handed the owner: its name, and what the agent said of it or its kind and size; while it is taken, how
 * far, and when it is gone from the database, where the computer still has it. One not opened yet stands out.
 */
@Composable
internal fun OttoFileRow(
    file: OttoFileItem,
    phase: OttoFilePhase,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val about = file.title ?: listOf(stringResource(file.kind.label()), file.size).joinToString(SEPARATOR)
    OtRow(
        title = file.name,
        onClick = onOpen,
        lead = {
            Image(
                imageVector = file.kind.icon(),
                contentDescription = null,
                modifier = Modifier.size(OtSpace.s16),
                colorFilter = ColorFilter.tint(OtTheme.colors.content04),
            )
        },
        line = when (phase) {
            OttoFilePhase.OnMac, OttoFilePhase.Saved -> about

            is OttoFilePhase.Downloading ->
                stringResource(Res.string.otto_file_downloading, (phase.progress * PERCENT).toInt())

            OttoFilePhase.Gone -> file.path?.let { path -> stringResource(Res.string.otto_file_gone, path) }
                ?: stringResource(Res.string.otto_file_gone_no_path)

            OttoFilePhase.Failed -> stringResource(Res.string.otto_file_failed)
        },
        isMedium = phase != OttoFilePhase.Saved,
        modifier = modifier.padding(horizontal = OtSpace.s4),
    )
}

private fun OttoFileKind.icon(): ImageVector {
    return when (this) {
        OttoFileKind.Markdown, OttoFileKind.Text -> Lucide.FileText
        OttoFileKind.Image -> Lucide.FileImage
        OttoFileKind.Pdf, OttoFileKind.Other -> Lucide.File
    }
}

private fun OttoFileKind.label(): StringResource {
    return when (this) {
        OttoFileKind.Markdown -> Res.string.otto_file_kind_markdown
        OttoFileKind.Text -> Res.string.otto_file_kind_text
        OttoFileKind.Image -> Res.string.otto_file_kind_image
        OttoFileKind.Pdf -> Res.string.otto_file_kind_pdf
        OttoFileKind.Other -> Res.string.otto_file_kind_other
    }
}

private const val SEPARATOR = " · "
private const val PERCENT = 100

@DsPreview
@Composable
private fun Preview() {
    OttoFileRow(
        file = OttoFileItem(
            fileId = "1",
            name = "report.md",
            mime = "text/markdown",
            size = "12 KB",
            kind = OttoFileKind.Markdown,
            title = "What the tests found",
            path = null,
        ),
        phase = OttoFilePhase.OnMac,
        onOpen = {},
    )
}
