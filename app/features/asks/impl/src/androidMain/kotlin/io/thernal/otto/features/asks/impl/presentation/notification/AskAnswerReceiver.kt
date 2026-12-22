package io.thernal.otto.features.asks.impl.presentation.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.RemoteInput
import io.thernal.otto.features.asks.api.domain.model.AskDecision
import io.thernal.otto.core.firebase.messaging.api.data.PushRenderer
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Allow / Deny, a choice's option, a question's option or own words, or a reply on an ask's notification, sent
 * without opening the app.
 */
class AskAnswerReceiver(
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
) : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        val askId = intent.getStringExtra(ASK_ID) ?: return
        val decisionName = intent.getStringExtra(DECISION)
        val decision = AskDecision.entries.find { decision -> decision.name == decisionName }
        val optionId = intent.getStringExtra(OPTION_ID)
        val answer = intent.getStringExtra(ANSWER)
        val isQuestion = intent.getBooleanExtra(QUESTION, false)
        val reply = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(REPLY)?.toString()
        // The system makes the receiver; the notifications it answers are the ones the app's start installed.
        val notifications = PushRenderer.installed as? AskNotifications ?: return
        val pending = goAsync()
        CoroutineScope(dispatcher).launch {
            try {
                val appContext = context.applicationContext
                when {
                    decision != null -> notifications.answer(context = appContext, askId = askId, decision = decision)
                    optionId != null -> notifications.choose(context = appContext, askId = askId, optionId = optionId)
                    answer != null -> notifications.answerQuestion(context = appContext, askId = askId, answer = answer)
                    reply.isNullOrBlank() -> Unit
                    isQuestion -> notifications.answerQuestion(context = appContext, askId = askId, answer = reply)
                    else -> notifications.reply(context = appContext, askId = askId, text = reply)
                }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ASK_ID = "askId"
        const val DECISION = "decision"
        const val OPTION_ID = "optionId"
        const val ANSWER = "answer"
        const val QUESTION = "question"
        const val REPLY = "reply"
    }
}
