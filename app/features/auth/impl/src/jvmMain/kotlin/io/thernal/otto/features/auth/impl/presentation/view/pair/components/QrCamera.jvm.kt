package io.thernal.otto.features.auth.impl.presentation.view.pair.components

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** A computer has no back camera to scan with: the viewfinder stays dark and the code is typed. */
@Composable
internal actual fun QrCamera(
    onScan: (String) -> Unit,
    modifier: Modifier,
) {
    Box(modifier = modifier)
}
