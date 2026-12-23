package io.thernal.otto.features.otto.impl.presentation.view.otto

import dev.mokkery.answering.calls
import dev.mokkery.answering.returns
import dev.mokkery.every
import dev.mokkery.everySuspend
import dev.mokkery.matcher.any
import dev.mokkery.mock
import io.thernal.otto.core.navigation.api.domain.DeepLinkSource
import io.thernal.otto.core.navigation.api.presentation.deeplink.DeepLinkIngress
import io.thernal.otto.core.testing.storeTest
import io.thernal.otto.features.otto.impl.OttoFixtures
import io.thernal.otto.features.otto.impl.domain.model.OTTO_FILE_MAX_BYTES
import io.thernal.otto.features.otto.impl.domain.model.OttoAction
import io.thernal.otto.features.otto.impl.domain.model.OttoActionOutcome
import io.thernal.otto.features.otto.impl.domain.model.OttoAssistant
import io.thernal.otto.features.otto.impl.domain.model.OttoAssistantState
import io.thernal.otto.features.otto.impl.domain.model.OttoDelivery
import io.thernal.otto.features.otto.impl.domain.model.OttoManager
import io.thernal.otto.features.otto.impl.domain.model.OttoMessage
import io.thernal.otto.features.otto.impl.domain.model.OttoPhoto
import io.thernal.otto.features.otto.impl.domain.model.OttoPickedFile
import io.thernal.otto.features.otto.impl.domain.model.OttoReply
import io.thernal.otto.features.otto.impl.domain.model.OttoReplyAuthor
import io.thernal.otto.features.otto.impl.domain.model.OttoRole
import io.thernal.otto.features.otto.impl.domain.model.OttoSay
import io.thernal.otto.features.otto.impl.domain.model.OttoSayCommand
import io.thernal.otto.features.otto.impl.domain.model.OttoSayKey
import io.thernal.otto.features.otto.impl.domain.model.OttoSayLink
import io.thernal.otto.features.otto.impl.domain.model.OttoUpload
import io.thernal.otto.features.otto.impl.domain.repository.OttoFileRepository
import io.thernal.otto.features.otto.impl.domain.repository.OttoRepository
import io.thernal.otto.features.otto.impl.presentation.view.otto.action.contract.OttoActionIntent
import io.thernal.otto.features.otto.impl.presentation.view.otto.action.model.OttoActionOutcomeItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.contract.OTTO_PAGE
import io.thernal.otto.features.otto.impl.presentation.view.otto.contract.OTTO_PHOTOS
import io.thernal.otto.features.otto.impl.presentation.view.otto.contract.OttoEffect
import io.thernal.otto.features.otto.impl.presentation.view.otto.contract.OttoIntent
import io.thernal.otto.features.otto.impl.presentation.view.otto.contract.OttoState
import io.thernal.otto.features.otto.impl.presentation.view.otto.contract.OttoUploadStatus
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoMacItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoPlace
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoSayIcon
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoSayKeyItem
import io.thernal.otto.features.sessions.api.domain.model.Mac
import io.thernal.otto.features.sessions.api.domain.repository.SessionSharedRepository
import io.thernal.otto.features.sessions.api.domain.repository.SpeechSharedRepository
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone

class OttoLogicTest {
    private val stored = MutableStateFlow(
        listOf(
            message(id = "1", taskId = null),
            message(id = "2", taskId = "work"),
            message(id = "3", taskId = "home"),
        ),
    )
    private val actions = MutableStateFlow(emptyList<OttoAction>())
    private val managers = MutableStateFlow(
        listOf(
            manager(macId = "work", isCurrent = false, waiting = 2),
            manager(macId = HOME_MAC, isCurrent = true, waiting = 0),
        ),
    )
    private val limits = mutableListOf<Int>()
    private val keyCommands = mutableListOf<OttoSayCommand>()
    private val opened = mutableListOf<String>()
    private val ottoFileRepository = mock<OttoFileRepository> {
        every { savedIds() } returns flowOf(emptySet())
    }
    private val ottoRepository = mock<OttoRepository> {
        every { assistant() } returns flowOf(
            OttoAssistant(
                macId = HOME_MAC,
                mac = "Home",
                state = OttoAssistantState.Idle,
                context = null,
                lastLine = null,
                isTyping = false,
            ),
        )
        every { search(any(), any()) } calls { (query: String, _: Int) ->
            stored.map { all -> all.filter { message -> message.text.contains(query) }.reversed() }
        }
        everySuspend {
            message(
                any(),
            )
        } calls { (id: String) -> stored.value.firstOrNull { message -> message.id == id } }
        everySuspend { countSince(any(), any()) } returns OTTO_PAGE * 2
        every { managers() } returns managers
        everySuspend { chooseManager(any()) } calls { (macId: String) ->
            managers.value = managers.value.map { manager -> manager.copy(isCurrent = manager.macId == macId) }
        }
        every { actions() } returns actions
        every { isScreenLockSet() } returns true
        everySuspend { runSayCommand(any()) } calls { (command: OttoSayCommand) ->
            keyCommands += command
            Unit
        }
        everySuspend { runAction(any(), any()) } returns OttoActionOutcome.Taken
        every { messages(any(), any()) } calls { (limit: Int, _: String?) ->
            limits += limit
            stored.map { all -> all.takeLast(limit) }
        }
    }
    private val macs = MutableStateFlow(listOf(mac(id = HOME_MAC, lastSeenAt = NOW)))
    private val now = MutableStateFlow(Instant.fromEpochMilliseconds(NOW))
    private val speechSharedRepository = mock<SpeechSharedRepository> {
        every { isAvailable } returns false
    }
    private val sessionSharedRepository = mock<SessionSharedRepository> {
        every { macs() } returns macs
        every { sessions() } returns flowOf(emptyList())
    }

    @Test
    fun `the main chat leaves workers' reports to their tasks and shows no turn with nothing to say`() = runTest {
        val worker = "Worker 5c1e9a07 in Otto (5c1e9a07-2b44-4c0e-9d61-0b7e3f1a2c55)"
        stored.value = listOf(
            message(id = "1", taskId = null),
            event(id = "2", taskId = "home", text = "$worker finished its turn: working\nverified: not said"),
            event(
                id = "3",
                taskId = "home",
                text = "$worker finished its turn: done\n- Shipped\nverified: make test",
            ),
            event(id = "4", taskId = "home", text = "$worker started."),
            event(id = "5", taskId = null, text = "Otto's session was renewed."),
        )
        storeTest(OttoState(), logic()) {
            skipAll()
            assertEquals(listOf("1", "5"), state.messages.map { message -> message.id })
        }
    }

    @Test
    fun `Otto's Mac is the one its assistant runs on and online until eleven minutes pass`() = runTest {
        storeTest(OttoState(), logic()) {
            skipAll()
            assertEquals(OttoMacItem(name = "Home", isOnline = true, age = "now"), state.mac)

            now.value = Instant.fromEpochMilliseconds(NOW) + 12.minutes
            advance(millis = 0)
            skipAll()
            assertEquals(OttoMacItem(name = "Home", isOnline = false, age = "12m"), state.mac)
        }
    }

    @Test
    fun `every computer's Otto is listed with the current first and one chosen moves the chat to it`() = runTest {
        macs.value = listOf(
            mac(id = HOME_MAC, lastSeenAt = NOW),
            mac(id = "work", lastSeenAt = NOW - 20.minutes.inWholeMilliseconds),
        )

        storeTest(OttoState(), logic()) {
            skipAll()
            assertEquals(listOf(HOME_MAC, "work"), state.managers.map { manager -> manager.macId })
            assertTrue(state.managers.first().isOnline)
            assertFalse(state.managers.last().isOnline)
            assertEquals(2, state.managers.last().waiting)

            send(OttoIntent.OpenManagers)
            skipAll()
            assertTrue(state.isChoosingManager)

            send(OttoIntent.ChooseManager(macId = "work"))
            skipAll()
            assertFalse(state.isChoosingManager)
            assertEquals("work", state.managers.first { manager -> manager.isCurrent }.macId)
        }
    }

    @Test
    fun `no Mac is shown while the assistant's is not among the Macs`() = runTest {
        macs.value = listOf(mac(id = "work", lastSeenAt = NOW))

        storeTest(OttoState(), logic()) {
            skipAll()
            assertNull(state.mac)
        }
    }

    @Test
    fun `the action cards reach the state and Run on one is sent with no prompt`() = runTest {
        actions.value = listOf(OttoFixtures.action(id = "-a1", taskId = "home"))

        storeTest(OttoState(), logic()) {
            skipAll()
            assertEquals(setOf("-a1"), state.actions.cards.keys)

            send(
                OttoIntent.Action(OttoActionIntent.Open(id = "-a1")),
                OttoIntent.Action(OttoActionIntent.Input(inputId = "version", value = "2.4.0")),
                OttoIntent.Action(OttoActionIntent.Input(inputId = "notes", value = "Fixes")),
            )
            skipAll()
            assertEquals("-a1", state.actions.sheet?.actionId)

            send(OttoIntent.Action(OttoActionIntent.Run))
            skipAll()
            assertEquals(OttoActionOutcomeItem.Taken, state.actions.sheet?.outcome)
            expectNoItems()
        }
    }

    @Test
    fun `a message found outside a task is read back to and scrolled to`() = runTest {
        storeTest(OttoState(), logic()) {
            send(OttoIntent.OpenSearch, OttoIntent.Query(text = "text 1"))
            advance(1_000)
            send(OttoIntent.OpenResult(id = "1"))
            skipAll()

            assertEquals("1", state.focusId)
            assertEquals(OTTO_PAGE * 3, state.limit)

            send(OttoIntent.Focused)
            skipAll()

            assertEquals(null, state.focusId)
        }
    }

    @Test
    fun `Otto's own window is shown where it runs in one, also while no session runs there`() = runTest {
        val home = OttoAssistant(
            macId = HOME_MAC,
            mac = "Home",
            state = OttoAssistantState.Idle,
            context = null,
            lastLine = null,
            isTyping = false,
            sessionId = "s",
            hasWindow = true,
        )
        val assistant = MutableStateFlow<OttoAssistant?>(home)
        every { ottoRepository.assistant() } returns assistant

        storeTest(OttoState(place = OttoPlace.Unknown), logic()) {
            skipAll()
            assertEquals(OttoPlace.Terminal(macId = HOME_MAC, sessionId = "s"), state.place)

            assistant.value = home.copy(sessionId = null)
            advance(1)
            skipAll()
            assertEquals(OttoPlace.Terminal(macId = HOME_MAC, sessionId = null), state.place)

            assistant.value = home.copy(hasWindow = false)
            advance(1)
            skipAll()
            assertEquals(OttoPlace.Chat, state.place)
        }
    }

    @Test
    fun `with no word of where Otto runs the messages kept are shown`() = runTest {
        every { ottoRepository.assistant() } returns emptyFlow()

        storeTest(OttoState(place = OttoPlace.Unknown), logic()) {
            skipAll()
            assertEquals(OttoPlace.Unknown, state.place)

            advance(4_000)
            skipAll()
            assertEquals(OttoPlace.Chat, state.place)
        }
    }

    @Test
    fun `nearing the top asks for one more page once until it is read`() = runTest {
        stored.value = List(OTTO_PAGE + 1) { index -> message(id = index.toString(), taskId = null) }

        storeTest(OttoState(), logic()) {
            skipAll()
            assertTrue(state.hasEarlier)

            send(OttoIntent.NearTop, OttoIntent.NearTop)
            skipAll()

            assertEquals(listOf(OTTO_PAGE, OTTO_PAGE * 2), limits)
            assertFalse(state.hasEarlier)
            assertEquals(OTTO_PAGE + 1, state.messages.size)
        }
    }

    @Test
    fun `a quick answer goes to the chat once however often it is tapped`() = runTest {
        val sent = mutableListOf<Pair<String, String?>>()
        everySuspend {
            ottoRepository.send(
                any(),
                any(),
                any(),
            )
        } calls { (text: String, taskId: String?, _: OttoReply?) ->
            sent.add(text to taskId)
        }

        storeTest(OttoState(), logic()) {
            send(
                OttoIntent.Reply(key = "3", text = "Yes"),
                OttoIntent.Reply(key = "3", text = "Yes"),
            )
            skipAll()

            assertEquals(listOf<Pair<String, String?>>("Yes" to null), sent)
            assertTrue("3" in state.replied)
        }
    }

    @Test
    fun `a quick answer that is not sent can be given again`() = runTest {
        everySuspend { ottoRepository.send(any(), any(), any()) } returns false

        storeTest(OttoState(), logic()) {
            send(OttoIntent.Reply(key = "3", text = "No"))
            skipAll()

            assertTrue(state.replied.isEmpty())
        }
    }

    @Test
    fun `a sent message clears the draft`() = runTest {
        everySuspend { ottoRepository.send(any(), any(), any(), any()) } returns true

        storeTest(OttoState(), logic()) {
            send(OttoIntent.Draft(text = "  Nə qaldı?  "), OttoIntent.Send)
            skipAll()

            assertEquals("", state.draft)
        }
    }

    @Test
    fun `photos are kept up to the limit taken off by place and a message may be photos alone`() = runTest {
        val sent = mutableListOf<List<OttoPhoto>>()
        everySuspend { ottoRepository.send(any(), any(), any(), any()) } calls { call ->
            @Suppress("UNCHECKED_CAST")
            sent += call.args[3] as List<OttoPhoto>
            true
        }
        val photos = (1..OTTO_PHOTOS + 1).map { n ->
            OttoPhoto(
                name = "$n.jpg",
                mime = "image/jpeg",
                bytes = byteArrayOf(),
            )
        }

        storeTest(OttoState(), logic()) {
            skipAll()
            photos.forEach { photo -> send(OttoIntent.AddPhoto(photo = photo)) }
            skipAll()
            assertEquals(OTTO_PHOTOS, state.photos.size)

            send(OttoIntent.RemovePhoto(index = 0), OttoIntent.Send)
            skipAll()

            assertTrue(state.photos.isEmpty())
            assertEquals(listOf(photos.subList(1, OTTO_PHOTOS)), sent.map { it.toList() })
        }
    }

    @Test
    fun `a file over the limit is refused with a message and never uploaded`() = runTest {
        var uploads = 0
        every { ottoRepository.uploadFile(any()) } calls {
            uploads++
            flowOf(1f)
        }

        storeTest(OttoState(), logic()) {
            skipAll()
            send(
                OttoIntent.AddFile(
                    file = OttoPickedFile(
                        uri = "content://big",
                        name = "big.zip",
                        mime = "application/zip",
                        size = 2 * OTTO_FILE_MAX_BYTES,
                    ),
                ),
            )
            advance(100)

            val effect = nextEffect()
            assertTrue(effect is OttoEffect.Message && effect.isError)
            assertTrue(state.attachments.isEmpty())
            assertEquals(0, uploads)
        }
    }

    @Test
    fun `a file uploads shows its progress goes with the message once uploaded and a failed one retries`() = runTest {
        val sent = mutableListOf<List<OttoUpload>>()
        every { ottoRepository.newFileId() } returns "f1"
        var isFailing = true
        every { ottoRepository.uploadFile(any()) } calls {
            flow {
                emit(0.5f)
                if (isFailing) error("offline") // TODO: Detekt [BracesOnIfStatements: Missing braces on this branch, add them.]
            }
        }
        everySuspend { ottoRepository.send(any(), any(), any(), any(), any()) } calls { call ->
            @Suppress("UNCHECKED_CAST")
            sent += call.args[4] as List<OttoUpload>
            true
        }
        val picked = OttoPickedFile(uri = "content://doc", name = "r.pdf", mime = "application/pdf", size = 100)

        storeTest(OttoState(), logic()) {
            skipAll()
            send(OttoIntent.AddFile(file = picked))
            skipAll()
            assertEquals(OttoUploadStatus.Failed, state.attachments.single().status)

            // Not in Storage: the message waits.
            send(OttoIntent.Send)
            skipAll()
            assertTrue(sent.isEmpty())
            assertEquals(1, state.attachments.size)

            isFailing = false
            every { ottoRepository.uploadFile(any()) } returns flowOf(0.5f, 1f)
            send(OttoIntent.RetryFile(id = "f1"))
            skipAll()
            assertEquals(OttoUploadStatus.Uploaded, state.attachments.single().status)

            send(OttoIntent.Send)
            skipAll()

            assertTrue(state.attachments.isEmpty())
            assertEquals(
                listOf(
                    listOf(
                        OttoUpload(
                            id = "f1",
                            uri = "content://doc",
                            name = "r.pdf",
                            mime = "application/pdf",
                            size = 100,
                        ),
                    ),
                ),
                sent,
            )
        }
    }

    @Test
    fun `a file taken off the draft is discarded from storage and photos and files share the limit`() = runTest {
        val discarded = mutableListOf<String>()
        var n = 0
        every { ottoRepository.newFileId() } calls { "f${n++}" }
        every { ottoRepository.uploadFile(any()) } returns flowOf(1f)
        everySuspend { ottoRepository.discardFile(any()) } calls { (file: OttoUpload) -> discarded += file.id }
        val picked = OttoPickedFile(uri = "content://doc", name = "r.pdf", mime = "application/pdf", size = 1)

        storeTest(OttoState(), logic()) {
            skipAll()
            send(OttoIntent.AddPhoto(photo = OttoPhoto(name = "a.jpg", mime = "image/jpeg", bytes = byteArrayOf())))
            repeat(OTTO_PHOTOS + 1) { send(OttoIntent.AddFile(file = picked)) }
            skipAll()
            assertEquals(OTTO_PHOTOS - 1, state.attachments.size)

            send(OttoIntent.RemoveFile(id = "f0"))
            skipAll()

            assertEquals(listOf("f0"), discarded)
            assertEquals(OTTO_PHOTOS - 2, state.attachments.size)
        }
    }

    @Test
    fun `a reply starts on a message with its words and author and task and is cancelled`() = runTest {
        stored.value = stored.value + message(
            id = "4",
            taskId = "home",
        ).copy(aboutTaskId = "home", text = "**Done**\n- all of it")

        storeTest(OttoState(), logic()) {
            skipAll()
            send(OttoIntent.StartReply(messageId = "4"))
            skipAll()

            assertEquals(
                OttoReply(messageId = "4", text = "Done all of it", author = OttoReplyAuthor.Otto, taskId = "home"),
                state.reply,
            )

            send(OttoIntent.StartReply(messageId = "3", selected = "  text\n 3 "))
            skipAll()

            assertEquals("text 3", state.reply?.text)
            assertEquals("3", state.reply?.messageId)

            send(OttoIntent.CancelReply)
            skipAll()

            assertNull(state.reply)
        }
    }

    @Test
    fun `a reply to a message the chat does not show starts nothing`() = runTest {
        storeTest(OttoState(), logic()) {
            skipAll()
            send(OttoIntent.StartReply(messageId = "nope"))
            skipAll()

            assertNull(state.reply)
        }
    }

    @Test
    fun `the send carries the reply and clears it`() = runTest {
        val sent = mutableListOf<OttoReply?>()
        everySuspend {
            ottoRepository.send(
                any(),
                any(),
                any(),
                any(),
            )
        } calls { call ->
            sent += call.args[2] as OttoReply?
            true
        }

        storeTest(OttoState(), logic()) {
            skipAll()
            send(OttoIntent.StartReply(messageId = "3"), OttoIntent.Draft(text = "Bunu da"), OttoIntent.Send)
            skipAll()

            assertNull(state.reply)
            assertEquals(
                listOf<OttoReply?>(
                    OttoReply(messageId = "3", text = "text 3", author = OttoReplyAuthor.Otto, taskId = "home"),
                ),
                sent,
            )

            send(OttoIntent.Draft(text = "Yenə"), OttoIntent.Send)
            skipAll()

            assertEquals(listOf(null), sent.drop(1))
        }
    }

    @Test
    fun `a quote found in the chat is scrolled to and lit for a moment`() = runTest {
        storeTest(OttoState(), logic()) {
            skipAll()
            send(OttoIntent.OpenQuote(messageId = "1"))
            advance(100)
            skipAll()

            assertEquals("1", state.focusId)
            assertEquals("1", state.highlightId)

            advance(2_000)
            skipAll()

            assertNull(state.highlightId)
        }
    }

    @Test
    fun `a quote whose message is not in this chat says so and opens nothing`() = runTest {
        storeTest(OttoState(), logic()) {
            skipAll()
            send(OttoIntent.OpenQuote(messageId = "ghost"))
            advance(100)

            val effect = nextEffect()
            assertTrue(effect is OttoEffect.Message && !effect.isError)
            assertNull(state.focusId)
            assertNull(state.highlightId)
        }
    }

    @Test
    fun `a message with a say keeps it for the thread`() = runTest {
        stored.value = listOf(message(id = "1", taskId = null).copy(say = say()))
        storeTest(OttoState(), logic()) {
            skipAll()

            val item = state.messages.single().say
            assertEquals("Which agent?", item?.title)
            assertEquals(OttoSayIcon.Git, item?.icon)
            assertEquals("otto://agent/m/s", item?.link?.route)
            assertEquals(listOf(key()), item?.keys?.toList())
        }
    }

    @Test
    fun `a key sends its command once however often it is tapped`() = runTest {
        storeTest(OttoState(), logic()) {
            skipAll()
            send(OttoIntent.SayKey(messageId = "1", key = key()))
            send(OttoIntent.SayKey(messageId = "1", key = key()))
            advance(100)
            skipAll()

            assertEquals(listOf(key().command), keyCommands)
            assertEquals(setOf("1"), state.sentSayKeys.toSet())
        }
    }

    @Test
    fun `a key not run says so and can be tapped again`() = runTest {
        everySuspend { ottoRepository.runSayCommand(any()) } calls { _: Any? -> error("not taken") }
        storeTest(OttoState(), logic()) {
            skipAll()
            send(OttoIntent.SayKey(messageId = "1", key = key()))
            advance(100)

            assertEquals(setOf("1"), nextState().sentSayKeys.toSet())
            assertTrue(nextState().sentSayKeys.isEmpty())
            val effect = nextEffect()
            assertTrue(effect is OttoEffect.Message && effect.isError)
        }
    }

    @Test
    fun `a key that starts an agent waits for the owner's check`() = runTest {
        val start = key(name = "agentStart")
        storeTest(OttoState(), logic()) {
            skipAll()
            send(OttoIntent.SayKey(messageId = "1", key = start))
            advance(100)

            assertEquals(OttoEffect.CheckSayKey(messageId = "1", key = start), nextEffect())
            assertTrue(keyCommands.isEmpty())

            send(OttoIntent.SayKeyConfirmed(messageId = "1", key = start))
            send(OttoIntent.SayKeyConfirmed(messageId = "1", key = start))
            advance(100)
            skipAll()

            assertEquals(listOf(start.command), keyCommands)
        }
    }

    @Test
    fun `a say's link is opened as the app's own route`() = runTest {
        storeTest(OttoState(), logic()) {
            skipAll()
            send(OttoIntent.SayLink(route = "otto://agent/m/s"))
            advance(100)

            assertEquals(listOf("otto://agent/m/s"), opened)
        }
    }

    private fun say(): OttoSay {
        return OttoSay(
            title = "Which agent?",
            body = "Two are idle.",
            glyph = null,
            icon = "git",
            isOpen = false,
            link = OttoSayLink(label = "Open", route = "otto://agent/m/s"),
            keys = listOf(OttoSayKey(label = "Figma", command = key().command, isPick = true)),
        )
    }

    private fun key(name: String = "tell"): OttoSayKeyItem {
        return OttoSayKeyItem(
            label = "Figma",
            command = OttoSayCommand(name = name, macId = "m", args = mapOf("text" to "Figma")),
            isPick = true,
        )
    }

    private fun logic(): OttoLogic {
        return OttoLogic(
            ottoRepository = ottoRepository,
            ottoFileRepository = ottoFileRepository,
            sessionSharedRepository = sessionSharedRepository,
            speechSharedRepository = speechSharedRepository,
            deepLinkIngress = object : DeepLinkIngress {
                override fun publish(
                    uri: String,
                    source: DeepLinkSource,
                ): Boolean {
                    return opened.add(uri)
                }
            },
            timeZone = { TimeZone.UTC },
            ticks = now,
            isActionRunAvailable = true,
        )
    }

    private fun manager(
        macId: String,
        isCurrent: Boolean,
        waiting: Int,
    ): OttoManager {
        return OttoManager(
            macId = macId,
            computer = macId,
            state = OttoAssistantState.Idle,
            lastLine = null,
            updatedAt = 1,
            waiting = waiting,
            isCurrent = isCurrent,
        )
    }

    private fun mac(
        id: String,
        lastSeenAt: Long,
    ): Mac {
        return Mac(id = id, name = "Home", aliases = emptyMap(), lastSeenAt = lastSeenAt)
    }

    private fun message(
        id: String,
        taskId: String?,
        text: String = "text $id",
    ): OttoMessage {
        return OttoMessage(
            id = id,
            role = OttoRole.Assistant,
            text = text,
            taskId = taskId,
            source = null,
            createdAt = id.toLongOrNull() ?: 0L,
            delivery = OttoDelivery.Delivered,
            actionId = null,
        )
    }

    private fun event(
        id: String,
        taskId: String?,
        text: String,
    ): OttoMessage {
        return message(id = id, taskId = taskId).copy(role = OttoRole.Event, text = text)
    }
}

private const val HOME_MAC = "home"
private const val NOW = 1_800_000_000_000L
