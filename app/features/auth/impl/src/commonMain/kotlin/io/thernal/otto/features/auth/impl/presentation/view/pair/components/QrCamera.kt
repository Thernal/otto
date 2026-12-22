package io.thernal.otto.features.auth.impl.presentation.view.pair.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** The back camera's picture, reporting the text of each QR code it reads. */
@Composable
internal expect fun QrCamera(
    onScan: (String) -> Unit,
    modifier: Modifier = Modifier,
)
