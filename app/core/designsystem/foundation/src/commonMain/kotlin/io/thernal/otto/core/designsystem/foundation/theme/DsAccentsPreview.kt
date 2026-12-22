package io.thernal.otto.core.designsystem.foundation.theme

import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewWrapper

/** A component in light, in dark and at 200 % text, each in three accent colours ([AccentsThemeWrapper]). */
@Preview(name = "light")
@Preview(name = "dark", uiMode = NIGHT)
@Preview(name = "text 200%", fontScale = 2f)
@PreviewWrapper(AccentsThemeWrapper::class)
annotation class DsAccentsPreview

/** Android's `Configuration.UI_MODE_NIGHT_YES`, which common code cannot name. */
private const val NIGHT = 0x20
