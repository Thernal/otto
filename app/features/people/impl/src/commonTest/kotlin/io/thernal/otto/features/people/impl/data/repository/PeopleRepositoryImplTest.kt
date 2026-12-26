package io.thernal.otto.features.people.impl.data.repository

import dev.mokkery.answering.returns
import dev.mokkery.everySuspend
import dev.mokkery.matcher.any
import dev.mokkery.mock
import dev.mokkery.verifySuspend
import io.thernal.otto.core.domain.failure.Failure
import io.thernal.otto.core.firebase.database.testing.FakeRealtimeDatabase
import io.thernal.otto.core.protocol.ProtocolJson
import io.thernal.otto.features.commands.api.domain.model.CommandName
import io.thernal.otto.features.commands.api.domain.model.CommandOutcome
import io.thernal.otto.features.commands.api.domain.repository.CommandSharedRepository
import io.thernal.otto.features.people.api.domain.model.PersonCommand
import io.thernal.otto.features.people.api.domain.model.PersonRequestState
import io.thernal.otto.features.people.impl.data.mapper.toDigest
import io.thernal.otto.features.people.impl.data.source.PeopleRemoteDataSourceImpl
import io.thernal.otto.features.people.impl.domain.model.Invite
import io.thernal.otto.features.people.impl.domain.model.RequestAnswer
import io.thernal.otto.features.people.impl.presentation.preview.PreviewRequest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

class PeopleRepositoryImplTest {
    private val commands = mock<CommandSharedRepository> {
        everySuspend { run(any(), any(), any()) } returns CommandOutcome.Done(output = null)
    }
    private val database = FakeRealtimeDatabase()

    private fun repository(key: String? = "EXAMPLE-KEY"): PeopleRepositoryImpl {
        return PeopleRepositoryImpl(
            peopleRemoteDataSource = PeopleRemoteDataSourceImpl(realtimeDatabase = database),
            projectKeyLocalDataSource = { key },
            commandSharedRepository = commands,
        )
    }

    @Test
    fun `people and requests are read, a node that cannot be is left out`() = runTest {
        database.set(
            path = "people",
            value = ProtocolJson.parseToJsonElement(
                """{"p1":{"macId":"m1","name":"Mira","state":"in","askedAt":1,
                "always":{"build":{"words":"Build","path":"~/shop","at":2}}},"p2":{"name":"broken"}}""",
            ),
        )
        database.set(
            path = "requests",
            value = ProtocolJson.parseToJsonElement(
                """{"r1":{"macId":"m1","mac":"Work-Mac","personId":"p1","person":"Mira","command":"build",
                "words":"Build","params":{"branch":"main"},"state":"asks","createdAt":1,"updatedAt":1}}""",
            ),
        )

        val person = repository().people().first().single()
        val request = repository().requests().first().single()

        assertEquals(listOf(PersonCommand(name = "build", path = "~/shop")), person.always)
        assertEquals(true, person.isIn)
        assertEquals(mapOf("branch" to "main"), request.params)
        assertEquals(PersonRequestState.Asks, request.state)
    }

    @Test
    fun `an answer names the request, what was shown and the folder`() = runTest {
        repository().answer(request = PreviewRequest, answer = RequestAnswer.Always, path = "~/shop")

        verifySuspend {
            commands.run(
                macId = "m1",
                name = CommandName.RequestAnswer,
                args = mapOf(
                    "requestId" to "r1",
                    "digest" to PreviewRequest.toDigest(),
                    "answer" to "always",
                    "path" to "~/shop",
                ),
            )
        }
    }

    @Test
    fun `an invitation gives the project's key and brings the link with its QR`() = runTest {
        everySuspend { commands.run(any(), any(), any()) } returns CommandOutcome.Done(
            output = """{"personId":"p1","url":"otto://join?code=c0de","qr":["10","01"],"expiresAt":5}""",
        )

        val invite = repository().invite(macId = "m1")

        assertEquals(Invite(personId = "p1", url = "otto://join?code=c0de", qr = listOf("10", "01")), invite)
        verifySuspend { commands.run("m1", CommandName.PersonInvite, mapOf("apiKey" to "EXAMPLE-KEY")) }
    }

    @Test
    fun `a phone with no project invites nobody, and an older computer fails plainly`() = runTest {
        val _ = assertFailsWith<Failure> { repository(key = null).invite(macId = "m1") }

        everySuspend { commands.run(any(), any(), any()) } returns CommandOutcome.Done(output = "ok")
        val _ = assertFailsWith<Failure> { repository().invite(macId = "m1") }
    }
}
