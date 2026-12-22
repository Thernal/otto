package io.thernal.otto.features.asks.impl.presentation.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.thernal.otto.core.firebase.messaging.api.data.PushRenderer
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Start again on a failed agent's notification, sent without opening the app. */
class AgentRestartReceiver(
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
) : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        val tag = intent.getStringExtra(TAG) ?: return
        val macId = intent.getStringExtra(MAC_ID) ?: return
        val sessionId = intent.getStringExtra(SESSION_ID) ?: return
        // The system makes the receiver; the notification it answers is one the app's start installed.
        val notifications = PushRenderer.installed as? AskNotifications ?: return
        val pending = goAsync()
        CoroutineScope(dispatcher).launch {
            try {
                notifications.startAgain(
                    context = context.applicationContext,
                    tag = tag,
                    macId = macId,
                    sessionId = sessionId,
                )
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val TAG = "tag"
        const val MAC_ID = "macId"
        const val SESSION_ID = "sessionId"
    }
}
