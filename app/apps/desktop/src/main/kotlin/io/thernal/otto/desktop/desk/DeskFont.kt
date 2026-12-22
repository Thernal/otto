package io.thernal.otto.desktop.desk

import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font

/**
 * Roboto Flex, bundled in the app's resources as one static instance per weight the design system sets (regular,
 * medium, semibold, bold): the desk's text, key and poster font, so its strings measure as the design's do.
 */
internal val DeskFont = FontFamily(
    listOf(400, 500, 600, 700).map { weight ->
        Font(resource = "fonts/RobotoFlex-$weight.ttf", weight = FontWeight(weight))
    },
)
