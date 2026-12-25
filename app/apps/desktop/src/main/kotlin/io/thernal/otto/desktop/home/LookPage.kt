package io.thernal.otto.desktop.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ExternalLink
import com.composables.icons.lucide.Lucide
import io.thernal.otto.core.designsystem.components.ot.OtBar
import io.thernal.otto.core.designsystem.components.ot.OtBarTitle
import io.thernal.otto.core.designsystem.components.ot.OtButton
import io.thernal.otto.core.designsystem.components.ot.OtDocument
import io.thernal.otto.core.designsystem.components.ot.OtEmphasis
import io.thernal.otto.core.designsystem.components.ot.OtIconButton
import io.thernal.otto.core.designsystem.components.ot.OtLinkCard
import io.thernal.otto.core.designsystem.foundation.ot.OtSpace
import java.awt.Desktop
import java.io.File
import java.net.URI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Something that waits for a look: a link to open elsewhere, or a file read here; Done takes it out of Waiting. */
@Composable
fun LookPage(look: HomeLook, data: HomeData, state: HomeState, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize()) {
        OtBar {
            OtBarTitle(look.title, Modifier.weight(1f))
            if (look.path != null) OtIconButton(Lucide.ExternalLink, "Open in its app", onClick = { openOutside(look.path) })
            OtButton("Done", onClick = { doneLook(look, data, state) }, emphasis = OtEmphasis.Primary, tooltip = "Takes it out of Waiting, opens the next")
            StatsKey(state)
        }
        when {
            look.url != null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                OtLinkCard(look.title, look.line, look.url) {
                    OtButton("Open in ${siteOf(look.url)}", onClick = { openOutside(look.url) }, emphasis = OtEmphasis.Secondary)
                }
            }
            look.path != null -> {
                val text = produceState<String?>(null, look.path) {
                    value = withContext(Dispatchers.IO) { runCatching { File(look.path.expandHome()).readText() }.getOrNull() }
                }.value
                Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), contentAlignment = Alignment.TopCenter) {
                    val density = LocalDensity.current
                    val growth = state.textSize / HomeState.TEXT_SIZE
                    CompositionLocalProvider(LocalDensity provides Density(density = density.density, fontScale = density.fontScale * growth)) {
                        OtDocument(
                            text ?: "",
                            Modifier.widthIn(max = DOCUMENT_WIDTH * growth).fillMaxWidth().padding(horizontal = OtSpace.s32, vertical = OtSpace.s24),
                        )
                    }
                }
            }
            else -> Spacer(Modifier.fillMaxSize())
        }
    }
}

/** A link's site as Open names it: GitLab, GitHub, Figma, or its host. */
private fun siteOf(url: String): String {
    val host = runCatching { URI(url).host }.getOrNull().orEmpty().removePrefix("www.")
    return when {
        "gitlab" in host -> "GitLab"
        "github" in host -> "GitHub"
        "figma" in host -> "Figma"
        else -> host.ifBlank { "browser" }
    }
}

/** Opens a link in the browser, or a file in its app. */
fun openOutside(target: String) {
    runCatching {
        if (target.startsWith("http")) Desktop.getDesktop().browse(URI(target)) else Desktop.getDesktop().open(File(target.expandHome()))
    }
}

private val DOCUMENT_WIDTH = 720.dp
