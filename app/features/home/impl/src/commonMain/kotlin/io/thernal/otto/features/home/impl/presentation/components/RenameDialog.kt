package io.thernal.otto.features.home.impl.presentation.components

import androidx.compose.runtime.Composable
import io.thernal.otto.core.designsystem.components.ot.OtNameDialog
import io.thernal.otto.core.designsystem.components.ot.OtNameWords
import org.jetbrains.compose.resources.stringResource
import otto.features.home.impl.generated.resources.Res
import otto.features.home.impl.generated.resources.rename
import otto.features.home.impl.generated.resources.rename_cancel
import otto.features.home.impl.generated.resources.rename_own
import otto.features.home.impl.generated.resources.rename_save

/** A new name for what was pressed and held; left empty, it is called as it was before the owner named it. */
@Composable
internal fun RenameDialog(
    name: String,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    OtNameDialog(
        name = name,
        words = OtNameWords(
            title = stringResource(Res.string.rename),
            placeholder = stringResource(Res.string.rename_own),
            save = stringResource(Res.string.rename_save),
            cancel = stringResource(Res.string.rename_cancel),
        ),
        onSave = onSave,
        onDismiss = onDismiss,
    )
}
