package io.thernal.otto.features.otto.impl.presentation.view.otto.file

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import java.io.File

@Composable
internal actual fun rememberOttoFileOpener(): OttoFileOpener {
    val context = LocalContext.current
    return remember(context) { AndroidOttoFileOpener(context = context) }
}

/**
 * A saved file reaches another app only as a `content://` URI of the app's FileProvider, read-only, for that one app;
 * the file stays under `otto-files/`. What the file holds is never run.
 */
private class AndroidOttoFileOpener(
    private val context: Context,
) : OttoFileOpener {
    override fun open(
        path: String,
        name: String,
        mime: String,
    ): Boolean {
        val uri = uriOf(path = path) ?: return false
        val view = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, mime.ifBlank { ANY_TYPE })
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        if (view.resolveActivity(context.packageManager) == null) {
            return false
        }
        return start(Intent.createChooser(view, name).withRead(uri = uri, name = name))
    }

    override fun share(
        path: String,
        name: String,
        mime: String,
    ): Boolean {
        val uri = uriOf(path = path) ?: return false
        val send = Intent(Intent.ACTION_SEND)
            .setType(mime.ifBlank { ANY_TYPE })
            .putExtra(Intent.EXTRA_STREAM, uri)
            .putExtra(Intent.EXTRA_TITLE, name)
        return start(Intent.createChooser(send, name).withRead(uri = uri, name = name))
    }

    private fun uriOf(path: String): Uri? {
        return try {
            FileProvider.getUriForFile(context, context.packageName + AUTHORITY_SUFFIX, File(path))
        } catch (
            @Suppress("SwallowedException") outside: IllegalArgumentException,
        ) {
            null
        }
    }

    /** The chooser passes the grant on to the app picked. */
    private fun Intent.withRead(
        uri: Uri,
        name: String,
    ): Intent {
        clipData = ClipData.newRawUri(name, uri)
        return addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    private fun start(intent: Intent): Boolean {
        return try {
            context.startActivity(intent)
            true
        } catch (
            @Suppress("SwallowedException") none: ActivityNotFoundException,
        ) {
            false
        }
    }
}

private const val AUTHORITY_SUFFIX = ".files"
private const val ANY_TYPE = "*/*"
