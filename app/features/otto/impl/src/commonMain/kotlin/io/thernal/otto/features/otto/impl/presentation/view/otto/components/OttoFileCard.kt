package io.thernal.otto.features.otto.impl.presentation.view.otto.components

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
import otto.features.otto.impl.generated.resources.otto_file_on_mac
import otto.features.otto.impl.generated.resources.otto_file_open
import otto.features.otto.impl.generated.resources.otto_file_saved
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.File
import com.composables.icons.lucide.FileText
import com.composables.icons.lucide.Image
import com.composables.icons.lucide.Lucide
import io.thernal.otto.core.designsystem.components.card.DsCard
import io.thernal.otto.core.designsystem.components.icon.DsIcon
import io.thernal.otto.core.designsystem.components.meter.DsMeter
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import io.thernal.otto.features.otto.impl.presentation.view.otto.file.model.OttoFileItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.file.model.OttoFileKind
import io.thernal.otto.features.otto.impl.presentation.view.otto.file.model.OttoFilePhase
import io.thernal.otto.features.otto.impl.presentation.view.otto.file.preview.OttoFileCardStatePreviewProvider
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** The card of one file: [file] and where it is now, [phase]. */
@Immutable
internal data class OttoFileCardState(
    val file: OttoFileItem,
    val phase: OttoFilePhase,
)

/**
 * A file Otto handed the owner: its name, what kind and how big, the sender's line on it, and where it is — still on
 * the Mac, being downloaded, saved on this phone, or gone from the database, which says where the Mac still has it. A
 * tap opens it.
 */
@Composable
internal fun OttoFileCard(
    state: State<OttoFileCardState>,
    onOpen: (OttoFileItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val card = state.value
    val file = card.file
    val colors = DsTheme.colors
    val typography = DsTheme.typography

    DsCard(modifier = modifier, onClick = { onOpen(file) }) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(DsTheme.space.space12),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DsIcon(
                icon = file.kind.icon(),
                contentDescription = stringResource(Res.string.otto_file_open),
                size = DsTheme.size.iconXl,
                tint = colors.content02,
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(DsTheme.space.space2)) {
                DsText(
                    text = file.name,
                    style = typography.label,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                file.title?.let { line ->
                    DsText(
                        text = line,
                        style = typography.caption,
                        color = colors.content02,
                        maxLines = TITLE_LINES,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                DsText(
                    text = stringResource(file.kind.label()) + SEPARATOR + file.size,
                    style = typography.caption,
                    color = colors.content03,
                    maxLines = 1,
                )
            }
        }
        OttoFileStatus(file = file, phase = card.phase)
    }
}

@Composable
private fun OttoFileStatus(
    file: OttoFileItem,
    phase: OttoFilePhase,
) {
    val colors = DsTheme.colors
    val caption = DsTheme.typography.caption

    when (phase) {
        OttoFilePhase.OnMac -> DsText(
            text = stringResource(Res.string.otto_file_on_mac),
            style = caption,
            color = colors.content03,
        )

        is OttoFilePhase.Downloading -> Column(verticalArrangement = Arrangement.spacedBy(DsTheme.space.space4)) {
            DsText(
                text = stringResource(Res.string.otto_file_downloading, (phase.progress * PERCENT).toInt()),
                style = caption,
                color = colors.content02,
            )
            DsMeter(left = phase.progress, modifier = Modifier.fillMaxWidth())
        }

        OttoFilePhase.Saved -> Row(
            horizontalArrangement = Arrangement.spacedBy(DsTheme.space.space4),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DsIcon(icon = Lucide.Check, contentDescription = null, size = DsTheme.size.iconSm, tint = colors.content02)
            DsText(text = stringResource(Res.string.otto_file_saved), style = caption, color = colors.content02)
        }

        OttoFilePhase.Gone -> DsText(
            text = file.path?.let { path -> stringResource(Res.string.otto_file_gone, path) }
                ?: stringResource(Res.string.otto_file_gone_no_path),
            style = caption,
            color = colors.attention,
        )

        OttoFilePhase.Failed -> DsText(
            text = stringResource(Res.string.otto_file_failed),
            style = caption,
            color = colors.danger,
        )
    }
}

private fun OttoFileKind.icon(): ImageVector {
    return when (this) {
        OttoFileKind.Markdown, OttoFileKind.Text -> Lucide.FileText
        OttoFileKind.Image -> Lucide.Image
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
private const val TITLE_LINES = 2
private const val PERCENT = 100

@DsPreview
@Composable
private fun Preview(@PreviewParameter(OttoFileCardStatePreviewProvider::class) state: OttoFileCardState) {
    OttoFileCard(state = rememberUpdatedState(state), onOpen = {})
}
