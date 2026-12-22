package io.thernal.otto.features.commands.api.presentation.check

import android.content.Context
import android.content.ContextWrapper
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

@Composable
actual fun rememberUserCheck(): UserCheck {
    val context = LocalContext.current
    return remember(context) { BiometricUserCheck(activity = context.fragmentActivity()) }
}

/** The system's prompt; with no `FragmentActivity` to show it on, it refuses. */
private class BiometricUserCheck(
    private val activity: FragmentActivity?,
) : UserCheck {
    override suspend fun confirm(
        title: String,
        subtitle: String,
    ): Boolean {
        val activity = activity ?: return false
        when (BiometricManager.from(activity).canAuthenticate(AUTHENTICATORS)) {
            // No screen lock is set: there is no owner to tell apart.
            BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED, BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE -> return true
        }
        return suspendCancellableCoroutine { continuation ->
            val callback = object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    continuation.resume(true)
                }

                // A finger not recognised is not an error: the prompt stays for another try.
                override fun onAuthenticationError(
                    errorCode: Int,
                    errString: CharSequence,
                ) {
                    continuation.resume(false)
                }
            }
            val prompt = BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), callback)
            val info = BiometricPrompt.PromptInfo.Builder()
                .setTitle(title)
                .setSubtitle(subtitle)
                .setAllowedAuthenticators(AUTHENTICATORS)
                .build()
            prompt.authenticate(info)
            continuation.invokeOnCancellation { activity.runOnUiThread(prompt::cancelAuthentication) }
        }
    }
}

private tailrec fun Context.fragmentActivity(): FragmentActivity? {
    return when (this) {
        is FragmentActivity -> this
        is ContextWrapper -> baseContext.fragmentActivity()
        else -> null
    }
}

private const val AUTHENTICATORS = BIOMETRIC_WEAK or DEVICE_CREDENTIAL
