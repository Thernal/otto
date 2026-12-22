package io.thernal.otto.core.designsystem.foundation.color

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import kotlinx.collections.immutable.persistentListOf

/**
 * The app's colour names over a Material 3 [ColorScheme]: pages are the surface, cards its containers, text the
 * on-surface roles, actions the primary. Nothing casts a shadow — elevation is the container's tone.
 */
fun dsColors(
    scheme: ColorScheme,
    isDark: Boolean,
): DsColors {
    return DsColors(
        background01 = scheme.surface,
        background02 = scheme.surfaceContainer,
        background03 = scheme.surfaceContainerHighest,
        background04 = scheme.surfaceContainerLowest,
        background05 = scheme.surfaceContainerLow,
        content01 = scheme.onSurface,
        content02 = scheme.onSurfaceVariant,
        content03 = scheme.outline,
        content04 = scheme.onSurface,
        content05 = scheme.onPrimary,
        interactive01 = scheme.primaryContainer,
        interactive02 = scheme.primary,
        interactiveDisabled = scheme.onSurface.copy(alpha = DISABLED_ALPHA),
        border01 = scheme.outlineVariant,
        border02 = scheme.outlineVariant,
        border03 = scheme.outline,
        overlay02 = scheme.onSurface.copy(alpha = OVERLAY_ALPHA),
        danger = scheme.error,
        dangerBg = scheme.errorContainer,
        attention = if (isDark) {
            DarkAttention
        } else {
            LightAttention
        },
        attentionBg = if (isDark) {
            DarkAttentionBg
        } else {
            LightAttentionBg
        },
        onAttention = if (isDark) {
            DarkOnAttention
        } else {
            LightOnAttention
        },
        onDanger = scheme.onError,
        finished = toned(isDark = isDark, dark = DarkFinished, light = LightFinished),
        onFinished = toned(isDark = isDark, dark = DarkOnFinished, light = LightOnFinished),
        focusRing = scheme.primary,
        shadow01 = Color.Transparent,
        shadow02 = Color.Transparent,
        accounts = if (isDark) {
            DarkAccounts
        } else {
            LightAccounts
        },
        hues = if (isDark) {
            DarkHues
        } else {
            LightHues
        },
    )
}

/** An account's colour: the old pastels' hues as Material containers (tone 90 light, 30 dark). */
private val LightAccounts = persistentListOf(
    Color(0xFFEDDCFF),
    Color(0xFFA7F2D0),
    Color(0xFFFFDCC5),
    Color(0xFFBDE9FF),
    Color(0xFFFFD8E8),
    Color(0xFFCBEEA5),
    Color(0xFF9CF0F5),
    Color(0xFFFFDAD9),
)
private val DarkAccounts = persistentListOf(
    Color(0xFF523C73),
    Color(0xFF00513A),
    Color(0xFF6D390A),
    Color(0xFF004D64),
    Color(0xFF6C3353),
    Color(0xFF334E18),
    Color(0xFF004F53),
    Color(0xFF733334),
)

/*
 * Things told apart by colour (the tasks): blue, orange, sky, purple, rose, teal — in that order, each the farthest
 * from those before it for normal, protan, deutan and tritan vision alike (their lightness differs on purpose: it is
 * what colour-blind eyes keep), so the first ones in use are the most distinct. None is the error red, the
 * attention amber or Otto's yellow. Accents are 3:1 or more on every page tone; inks 10:1 on their containers.
 */
private val LightHues = persistentListOf(
    DsHue(accent = Color(0xFF1659B5), container = Color(0xFFE0ECFE), onContainer = Color(0xFF123260)),
    DsHue(accent = Color(0xFFC56400), container = Color(0xFFFFE6D6), onContainer = Color(0xFF502601)),
    DsHue(accent = Color(0xFF0089B5), container = Color(0xFFD4F0FE), onContainer = Color(0xFF01384C)),
    DsHue(accent = Color(0xFF93398E), container = Color(0xFFFDE1FA), onContainer = Color(0xFF4B1F48)),
    DsHue(accent = Color(0xFFBF425B), container = Color(0xFFFEE4E6), onContainer = Color(0xFF571A26)),
    DsHue(accent = Color(0xFF098585), container = Color(0xFFC9F5F4), onContainer = Color(0xFF013B3B)),
)
private val DarkHues = persistentListOf(
    DsHue(accent = Color(0xFF76ACFC), container = Color(0xFF1F3351), onContainer = Color(0xFFD5E6FF)),
    DsHue(accent = Color(0xFFF7A062), container = Color(0xFF4A2A12), onContainer = Color(0xFFFBDECC)),
    DsHue(accent = Color(0xFF6BD3FE), container = Color(0xFF04384B), onContainer = Color(0xFFCAEBFA)),
    DsHue(accent = Color(0xFFD98CD2), container = Color(0xFF442741), onContainer = Color(0xFFF5DCF2)),
    DsHue(accent = Color(0xFFE37A89), container = Color(0xFF4D252B), onContainer = Color(0xFFFEDADD)),
    DsHue(accent = Color(0xFF10CACA), container = Color(0xFF013B3B), onContainer = Color(0xFFC7EDED)),
)

/** Material has no warning role; an amber at the error role's contrast. */
private val LightAttention = Color(0xFF8A5100)
private val DarkAttention = Color(0xFFFFB870)
private val LightAttentionBg = Color(0xFFFFDDB8)
private val DarkAttentionBg = Color(0xFF4B2E00)
private val LightOnAttention = Color(0xFFFFFFFF)
private val DarkOnAttention = Color(0xFF2E1800)

/** The [dark] colour on a dark scheme, else the [light] one. */
private fun toned(
    isDark: Boolean,
    dark: Color,
    light: Color,
): Color {
    return if (isDark) {
        dark
    } else {
        light
    }
}

/*
 * Finished, unseen: a green far from the working teal on the hue wheel, 4.5:1 or more on every page tone, so the
 * word is drawn in it too; the ink on its disc 7:1. The owner asked for a colour that catches the eye (2026-11-27).
 */
private val LightFinished = Color(0xFF2E7D32)
private val DarkFinished = Color(0xFF7DD87F)
private val LightOnFinished = Color(0xFFFFFFFF)
private val DarkOnFinished = Color(0xFF00390A)

private const val DISABLED_ALPHA = 0.12f
private const val OVERLAY_ALPHA = 0.08f
