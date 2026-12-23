package io.thernal.otto.features.asks.impl.presentation.notification

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.RemoteInput
import otto.features.asks.impl.generated.resources.Res
import otto.features.asks.impl.generated.resources.asks_agents_channel
import otto.features.asks.impl.generated.resources.asks_allow
import otto.features.asks.impl.generated.resources.asks_channel
import otto.features.asks.impl.generated.resources.asks_closed
import otto.features.asks.impl.generated.resources.asks_deny
import otto.features.asks.impl.generated.resources.asks_not_started
import otto.features.asks.impl.generated.resources.asks_open
import otto.features.asks.impl.generated.resources.asks_otto_channel
import otto.features.asks.impl.generated.resources.asks_own_answer
import otto.features.asks.impl.generated.resources.asks_own_answer_label
import otto.features.asks.impl.generated.resources.asks_quiet_channel
import otto.features.asks.impl.generated.resources.asks_reply
import otto.features.asks.impl.generated.resources.asks_reply_label
import otto.features.asks.impl.generated.resources.asks_start_again
import otto.features.asks.impl.generated.resources.asks_starting_again
import io.thernal.otto.core.domain.failure.Failure
import io.thernal.otto.core.domain.safecall.safeCall
import io.thernal.otto.core.firebase.messaging.api.data.PushMessage
import io.thernal.otto.core.firebase.messaging.api.data.PushRenderer
import io.thernal.otto.core.protocol.AskOptionDto
import io.thernal.otto.core.protocol.ProtocolJson
import io.thernal.otto.core.protocol.PushDto
import io.thernal.otto.core.protocol.PushKind
import io.thernal.otto.features.asks.api.domain.model.AskDecision
import io.thernal.otto.features.asks.impl.domain.repository.AgentRestartRepository
import io.thernal.otto.features.asks.impl.domain.repository.AskRepository
import io.thernal.otto.features.asks.impl.presentation.notification.mapper.ACTIONS_MAX
import io.thernal.otto.features.asks.impl.presentation.notification.mapper.chatKey
import io.thernal.otto.features.asks.impl.presentation.notification.mapper.completedBy
import io.thernal.otto.features.asks.impl.presentation.notification.mapper.isCut
import io.thernal.otto.features.asks.impl.presentation.notification.mapper.openedOut
import io.thernal.otto.features.asks.impl.presentation.notification.mapper.toPushNotice
import io.thernal.otto.features.asks.impl.presentation.notification.model.NoticeActions
import io.thernal.otto.features.asks.impl.presentation.notification.model.NoticeChannel
import io.thernal.otto.features.asks.impl.presentation.notification.model.PushNotice
import io.thernal.otto.features.commands.api.domain.model.CommandOutcome
import io.thernal.otto.features.sessions.api.domain.repository.SessionSharedRepository
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.jetbrains.compose.resources.getString

/**
 * The computers' pushes as notifications, each as [toPushNotice] draws it: what needs the owner on a channel that may
 * interrupt, with its keys — Yes / No, a choice's or a question's options and a field for own words, a reply field,
 * Open, and Start again for a failed agent — an agent's note, Otto's messages, and a done agent or a ready line without
 * a sound. A chat shows one notification: the newest takes the place of the one before, except a note over an ask still
 * open, which stays. A tap lands at the push's route. An ask the computer closed is removed; a command's
 * result, which an older daemon still pushes, shows nothing. A session's message without a route is firebase-kit's.
 * A push about an agent also reads what it wrote since and keeps it on the phone, so its chat opens with it.
 */
class AskNotifications(
    private val askRepository: AskRepository,
    private val agentRestartRepository: AgentRestartRepository,
    private val sessionSharedRepository: SessionSharedRepository,
) : PushRenderer {
    override fun render(
        context: Context,
        message: PushMessage,
    ): Boolean {
        val push = message.toPushDto() ?: return false
        when (push.kind) {
            PushKind.AskClosed -> {
                val manager = NotificationManagerCompat.from(context)
                manager.askNotification(askId = push.id)?.let { posted -> manager.cancel(posted.tag, posted.id) }
            }

            PushKind.Result -> Unit

            PushKind.Ask, PushKind.Inbox -> {
                // Called on the push service's worker thread, where waiting for the ask and the strings is fine.
                val full = runBlocking { completed(push) }
                val notice = full.toPushNotice() ?: return false
                runBlocking {
                    post(context = context, push = full, notice = notice)
                    sessionSharedRepository.keepHistoryOf(push = full)
                }
            }
        }
        return true
    }

    suspend fun answer(
        context: Context,
        askId: String,
        decision: AskDecision,
    ) {
        send(context = context, askId = askId) { askRepository.answer(askId = askId, decision = decision) }
    }

    suspend fun choose(
        context: Context,
        askId: String,
        optionId: String,
    ) {
        send(context = context, askId = askId) { askRepository.choose(askId = askId, optionId = optionId) }
    }

    suspend fun reply(
        context: Context,
        askId: String,
        text: String,
    ) {
        send(context = context, askId = askId) { askRepository.reply(askId = askId, text = text) }
    }

    /** A notification answers only a question asked alone. */
    suspend fun answerQuestion(
        context: Context,
        askId: String,
        answer: String,
    ) {
        send(context = context, askId = askId) {
            askRepository.answerQuestions(askId = askId, answers = listOf(answer))
        }
    }

    /**
     * The failed agent's notification says it is starting, then goes; refused, it says why; not taken (no connection,
     * the computer off), it is shown again as it was, so another tap tries again.
     */
    suspend fun startAgain(
        context: Context,
        tag: String,
        macId: String,
        sessionId: String,
    ) {
        val manager = NotificationManagerCompat.from(context)
        val posted = manager.activeNotifications
            .find { posted -> posted.tag == tag && posted.id == CHAT_NOTIFICATION_ID }
            ?.notification
        val title = posted?.extras?.getCharSequence(NotificationCompat.EXTRA_TITLE)
        val starting = status(context = context, title = title, text = getString(Res.string.asks_starting_again))
        notify(manager = manager, tag = tag, notification = starting)
        val outcome = safeCall {
            withTimeoutOrNull(RESTART_TIMEOUT) {
                agentRestartRepository.startAgain(macId = macId, sessionId = sessionId)
            } ?: CommandOutcome.Unanswered
        }.getOrElse { CommandOutcome.Unanswered }
        val error = when (outcome) {
            is CommandOutcome.Done -> {
                manager.cancel(tag, CHAT_NOTIFICATION_ID)
                return
            }

            is CommandOutcome.Failed -> outcome.error

            is CommandOutcome.Rejected -> outcome.error

            CommandOutcome.Unanswered -> null
        }
        val shown = if (error == null) {
            posted?.quietly()
        } else {
            status(context = context, title = title, text = getString(Res.string.asks_not_started, error))
        }
        if (shown == null) {
            manager.cancel(tag, CHAT_NOTIFICATION_ID)
        } else {
            notify(manager = manager, tag = tag, notification = shown)
        }
    }

    /** A silent line in a notification's place. */
    private suspend fun status(
        context: Context,
        title: CharSequence?,
        text: String,
    ): Notification {
        ensureChannel(context = context, channel = NoticeChannel.NeedsYou)
        return NotificationCompat.Builder(context, NoticeChannel.NeedsYou.id())
            .setSmallIcon(context.markIcon())
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setSilent(true)
            .setAutoCancel(true)
            .build()
    }

    /**
     * Sent, the notification goes; the ask gone, it says so; not sent (no connection), it is shown again as it was,
     * so another tap tries again — a reply field otherwise keeps spinning.
     */
    private suspend fun send(
        context: Context,
        askId: String,
        answer: suspend () -> Boolean,
    ) {
        val manager = NotificationManagerCompat.from(context)
        val sent = safeCall { withTimeoutOrNull(ANSWER_TIMEOUT) { answer() } ?: throw Failure(message = "Timed out") }
        val posted = manager.askNotification(askId = askId)
        val isAnswered = sent.getOrElse {
            posted?.let { shown ->
                notify(
                    manager = manager,
                    tag = shown.tag,
                    notification = shown.notification.quietly(),
                )
            }
            return
        }
        if (isAnswered) {
            posted?.let { shown -> manager.cancel(shown.tag, shown.id) }
            return
        }
        val closed = NotificationCompat.Builder(context, NoticeChannel.NeedsYou.id())
            .setSmallIcon(context.markIcon())
            .setContentText(getString(Res.string.asks_closed))
            .setTimeoutAfter(CLOSED_SHOWN_FOR.inWholeMilliseconds)
            .setSilent(true)
            .build()
        posted?.let { shown -> notify(manager = manager, tag = shown.tag, notification = closed) }
    }

    /** A push the computer cut, filled from its ask; as it came when that is not read. */
    private suspend fun completed(push: PushDto): PushDto {
        if (!push.isCut()) {
            return push
        }
        val ask = askRepository.find(askId = push.id) ?: return push
        return push.completedBy(ask)
    }

    private suspend fun post(
        context: Context,
        push: PushDto,
        notice: PushNotice,
    ) {
        val manager = NotificationManagerCompat.from(context)
        // An ask or a card has its time: one already past it is not worth a notification.
        val left = push.expiresAt?.toLongOrNull()?.let { expiresAt -> expiresAt - System.currentTimeMillis() }
        val isExpired = left != null && left <= 0
        if (isExpired || !manager.areNotificationsEnabled()) {
            return
        }
        ensureChannel(context = context, channel = notice.channel)
        val builder = NotificationCompat.Builder(context, notice.channel.id())
            .setSmallIcon(context.markIcon())
            .setContentTitle(push.title)
            .setContentText(push.body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(push.openedOut()))
            .setPriority(notice.channel.priority())
            .setSilent(notice.channel == NoticeChannel.Quiet)
            .setContentIntent(openIntent(context = context, link = notice.link))
        val chat = push.chatKey()
        addActions(context = context, builder = builder, push = push, notice = notice, chat = chat)
        left?.let(builder::setTimeoutAfter)
        val notification = if (push.kind == PushKind.Ask) {
            // Not cancelled on a tap: an ask the app answers is closed by the computer, which pushes `askClosed`.
            builder.addExtras(Bundle().apply { putString(EXTRA_ASK_ID, push.id) }).build()
        } else {
            // The chat's notification still up is changed without a second sound.
            builder.setAutoCancel(true).setOnlyAlertOnce(true).build()
        }
        val shown = manager.activeNotifications.find { posted ->
            posted.tag == chat && posted.id == CHAT_NOTIFICATION_ID
        }
        val isAskOpen = shown?.notification?.extras?.containsKey(EXTRA_ASK_ID) == true
        if (push.kind != PushKind.Ask && isAskOpen) {
            // What the agent waits for stays in sight; the note is in its chat.
            return
        }
        notify(manager = manager, tag = chat, notification = notification)
    }

    private suspend fun addActions(
        context: Context,
        builder: NotificationCompat.Builder,
        push: PushDto,
        notice: PushNotice,
        chat: String,
    ) {
        when (val actions = notice.actions) {
            NoticeActions.None -> Unit

            // No, then Yes: the order every ask of the app's shows its answers in.
            NoticeActions.Permission ->
                builder
                    .addAction(action(context = context, askId = push.id, decision = AskDecision.Deny))
                    .addAction(action(context = context, askId = push.id, decision = AskDecision.Allow))

            NoticeActions.Reply ->
                builder.addAction(replyAction(context = context, askId = push.id, isQuestion = false))

            is NoticeActions.Choices -> actions.options.forEachIndexed { index, option ->
                builder.addAction(choiceAction(context = context, askId = push.id, option = option, index = index))
            }

            is NoticeActions.Question -> {
                actions.options.forEachIndexed { index, option ->
                    builder.addAction(
                        questionAction(context = context, askId = push.id, option = option, index = index),
                    )
                }
                if (actions.hasOwnAnswer) {
                    builder.addAction(replyAction(context = context, askId = push.id, isQuestion = true))
                }
            }

            NoticeActions.Open -> builder.addAction(openAction(context = context, link = notice.link))

            is NoticeActions.OpenOrStartAgain ->
                builder
                    .addAction(openAction(context = context, link = notice.link))
                    .addAction(startAgainAction(context = context, tag = chat, agent = actions))
        }
    }

    private suspend fun openAction(
        context: Context,
        link: String?,
    ): NotificationCompat.Action {
        return NotificationCompat.Action.Builder(
            0,
            getString(Res.string.asks_open),
            openIntent(context = context, link = link),
        )
            .build()
    }

    private suspend fun startAgainAction(
        context: Context,
        tag: String,
        agent: NoticeActions.OpenOrStartAgain,
    ): NotificationCompat.Action {
        val intent = Intent(context, AgentRestartReceiver::class.java)
            .putExtra(AgentRestartReceiver.TAG, tag)
            .putExtra(AgentRestartReceiver.MAC_ID, agent.macId)
            .putExtra(AgentRestartReceiver.SESSION_ID, agent.sessionId)
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            tag.hashCode(),
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Action.Builder(0, getString(Res.string.asks_start_again), pendingIntent)
            // It starts an agent on the computer: never from a locked phone.
            .setAuthenticationRequired(true)
            .build()
    }

    private suspend fun action(
        context: Context,
        askId: String,
        decision: AskDecision,
    ): NotificationCompat.Action {
        val label = when (decision) {
            AskDecision.Allow -> getString(Res.string.asks_allow)
            AskDecision.Deny -> getString(Res.string.asks_deny)
        }
        val intent = Intent(context, AskAnswerReceiver::class.java)
            .putExtra(AskAnswerReceiver.ASK_ID, askId)
            .putExtra(AskAnswerReceiver.DECISION, decision.name)
        val pendingIntent = broadcast(context = context, askId = askId, action = decision.ordinal, intent = intent)
        return NotificationCompat.Action.Builder(0, label, pendingIntent)
            // Allowing runs a command on the Mac: never from a locked phone.
            .setAuthenticationRequired(decision == AskDecision.Allow)
            .build()
    }

    private fun choiceAction(
        context: Context,
        askId: String,
        option: AskOptionDto,
        index: Int,
    ): NotificationCompat.Action {
        val intent = Intent(context, AskAnswerReceiver::class.java)
            .putExtra(AskAnswerReceiver.ASK_ID, askId)
            .putExtra(AskAnswerReceiver.OPTION_ID, option.id)
        val pendingIntent = broadcast(context = context, askId = askId, action = index, intent = intent)
        return NotificationCompat.Action.Builder(0, option.label, pendingIntent)
            // A choice goes on with the session on the Mac: never from a locked phone.
            .setAuthenticationRequired(true)
            .build()
    }

    private fun questionAction(
        context: Context,
        askId: String,
        option: AskOptionDto,
        index: Int,
    ): NotificationCompat.Action {
        val intent = Intent(context, AskAnswerReceiver::class.java)
            .putExtra(AskAnswerReceiver.ASK_ID, askId)
            .putExtra(AskAnswerReceiver.ANSWER, option.label)
        val pendingIntent = broadcast(context = context, askId = askId, action = index, intent = intent)
        return NotificationCompat.Action.Builder(0, option.label, pendingIntent)
            // An answer goes on with the session on the Mac: never from a locked phone.
            .setAuthenticationRequired(true)
            .build()
    }

    private suspend fun replyAction(
        context: Context,
        askId: String,
        isQuestion: Boolean,
    ): NotificationCompat.Action {
        val (label, inputLabel) = if (isQuestion) {
            Res.string.asks_own_answer to Res.string.asks_own_answer_label
        } else {
            Res.string.asks_reply to Res.string.asks_reply_label
        }
        val input = RemoteInput.Builder(AskAnswerReceiver.REPLY)
            .setLabel(getString(inputLabel))
            .build()
        val intent = Intent(context, AskAnswerReceiver::class.java)
            .putExtra(AskAnswerReceiver.ASK_ID, askId)
            .putExtra(AskAnswerReceiver.QUESTION, isQuestion)
        val pendingIntent = broadcast(
            context = context,
            askId = askId,
            // The last one: a question's options are fewer when it comes with them.
            action = ACTIONS_MAX - 1,
            intent = intent,
            // The system writes the typed reply into the intent.
            isMutable = true,
        )
        return NotificationCompat.Action.Builder(0, getString(label), pendingIntent)
            .addRemoteInput(input)
            .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_REPLY)
            .setAllowGeneratedReplies(false)
            // A reply is the session's next instruction: never from a locked phone.
            .setAuthenticationRequired(true)
            .build()
    }

    private fun notify(
        manager: NotificationManagerCompat,
        tag: String,
        notification: Notification,
    ) {
        try {
            manager.notify(tag, CHAT_NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // POST_NOTIFICATIONS was revoked between the check and the post.
        }
    }
}

/** The notification of the ask [askId], in whichever chat it is up. */
private fun NotificationManagerCompat.askNotification(askId: String): StatusBarNotification? {
    return activeNotifications.find { posted -> posted.notification.extras.getString(EXTRA_ASK_ID) == askId }
}

/** The notification shown again as it was, with no sound: nothing new happened. */
private fun Notification.quietly(): Notification {
    flags = flags or Notification.FLAG_ONLY_ALERT_ONCE
    return this
}

private fun NoticeChannel.id(): String {
    return when (this) {
        NoticeChannel.NeedsYou -> "asks"
        NoticeChannel.Agents -> "agents"
        NoticeChannel.Otto -> "otto"
        NoticeChannel.Quiet -> "quiet"
    }
}

private fun NoticeChannel.priority(): Int {
    return when (this) {
        NoticeChannel.NeedsYou -> NotificationCompat.PRIORITY_HIGH
        NoticeChannel.Agents, NoticeChannel.Otto -> NotificationCompat.PRIORITY_DEFAULT
        NoticeChannel.Quiet -> NotificationCompat.PRIORITY_LOW
    }
}

// A chat's notification is told apart by its tag, the chat's key; an ask's carries the ask's id in its extras.
private const val CHAT_NOTIFICATION_ID = 1
private const val EXTRA_ASK_ID = "io.thernal.otto.askId"

private val ANSWER_TIMEOUT = 8.seconds

// Within the few seconds a high-priority push lets the app work in the background.
private val KEEP_HISTORY_TIMEOUT = 8.seconds

/** An agent's route, `otto://agent/{macId}/{sessionId}`, with `?at=…` after it for where it lands. */
private const val AGENT_ROUTE = "otto://agent/"
private const val ROUTE_QUERY = "?"
private const val ROUTE_SEPARATOR = "/"
private val CLOSED_SHOWN_FOR = 30.seconds

// Past the wait for the computer to take a command and its withdrawal, within a broadcast's own limit.
private val RESTART_TIMEOUT = 45.seconds

/** The agent's chat as it stands, read once its notification is up: what is not read in time is read on opening. */
private suspend fun SessionSharedRepository.keepHistoryOf(push: PushDto) {
    val (macId, sessionId) = push.route?.removePrefix(AGENT_ROUTE)?.takeIf { rest -> rest != push.route }
        ?.substringBefore(ROUTE_QUERY)
        ?.split(ROUTE_SEPARATOR)
        ?.takeIf { parts -> parts.size == 2 && parts.none(String::isEmpty) }
        ?: return
    val _ = safeCall { withTimeoutOrNull(KEEP_HISTORY_TIMEOUT) { keepHistory(macId = macId, sessionId = sessionId) } }
}

private suspend fun ensureChannel(
    context: Context,
    channel: NoticeChannel,
) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
        return
    }
    val manager = context.getSystemService(NotificationManager::class.java) ?: return
    val (name, importance) = when (channel) {
        NoticeChannel.NeedsYou -> Res.string.asks_channel to NotificationManager.IMPORTANCE_HIGH
        NoticeChannel.Agents -> Res.string.asks_agents_channel to NotificationManager.IMPORTANCE_DEFAULT
        NoticeChannel.Otto -> Res.string.asks_otto_channel to NotificationManager.IMPORTANCE_DEFAULT
        NoticeChannel.Quiet -> Res.string.asks_quiet_channel to NotificationManager.IMPORTANCE_LOW
    }
    // Created each time: the name follows the language.
    manager.createNotificationChannel(NotificationChannel(channel.id(), getString(name), importance))
}

/** The app; with a [link], the app at it. */
private fun openIntent(
    context: Context,
    link: String?,
): PendingIntent? {
    val intent = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return null
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    if (link != null) {
        intent.data = Uri.parse(link)
    }
    return PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE)
}

private fun broadcast(
    context: Context,
    askId: String,
    action: Int,
    intent: Intent,
    isMutable: Boolean = false,
): PendingIntent {
    // One request code per ask and action, or one action's intent replaces another's.
    val requestCode = askId.hashCode() * ACTIONS_MAX + action
    val mutability = if (isMutable) {
        PendingIntent.FLAG_MUTABLE
    } else {
        PendingIntent.FLAG_IMMUTABLE
    }
    return PendingIntent.getBroadcast(context, requestCode, intent, mutability or PendingIntent.FLAG_UPDATE_CURRENT)
}

private fun PushMessage.toPushDto(): PushDto? {
    val element = JsonObject(data.mapValues { (_, value) -> JsonPrimitive(value) })
    return try {
        ProtocolJson.decodeFromJsonElement(deserializer = PushDto.serializer(), element = element)
    } catch (
        // Not one of the Mac's pushes: firebase-kit's to show.
        @Suppress("SwallowedException") other: SerializationException,
    ) {
        null
    }
}

/** The mark the app names in its manifest for the status bar: the app's own icon is a blot at that size. */
private fun Context.markIcon(): Int {
    val named = packageManager.getApplicationInfo(packageName, PackageManager.GET_META_DATA).metaData?.getInt(MARK_KEY)
    return named?.takeIf { icon -> icon != 0 } ?: applicationInfo.icon
}

private const val MARK_KEY = "com.google.firebase.messaging.default_notification_icon"
