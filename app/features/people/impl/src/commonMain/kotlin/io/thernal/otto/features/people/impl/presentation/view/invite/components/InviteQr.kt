package io.thernal.otto.features.people.impl.presentation.view.invite.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.thernal.otto.core.designsystem.foundation.ot.OtSpace
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import kotlin.math.floor
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import org.jetbrains.compose.resources.stringResource
import otto.features.people.impl.generated.resources.Res
import otto.features.people.impl.generated.resources.people_invite_qr

/** The invitation's link as a QR, black on white in either theme: a camera reads it only so. */
@Composable
internal fun InviteQr(
    rows: ImmutableList<String>,
    modifier: Modifier = Modifier,
) {
    val label = stringResource(Res.string.people_invite_qr)
    Canvas(
        modifier = modifier
            .size(240.dp)
            .background(color = Color.White, shape = RoundedCornerShape(OtTheme.metrics.radiusLg))
            .padding(OtSpace.s16)
            .semantics { contentDescription = label },
    ) {
        if (rows.isEmpty()) {
            return@Canvas
        }
        // Whole pixels, so no light line shows between two dark cells.
        val cell = floor(size.width / rows.size).coerceAtLeast(1f)
        val start = floor((size.width - cell * rows.size) / 2)
        rows.forEachIndexed { y, row ->
            row.forEachIndexed { x, module ->
                if (module == '1') {
                    drawRect(
                        color = Color.Black,
                        topLeft = Offset(x = start + x * cell, y = start + y * cell),
                        size = Size(width = cell, height = cell),
                    )
                }
            }
        }
    }
}

@DsPreview
@Composable
private fun Preview() {
    InviteQr(rows = persistentListOf("101", "010", "101"))
}
