package io.thernal.otto.features.people.impl.data.repository

import io.thernal.otto.core.domain.failure.Failure
import io.thernal.otto.core.protocol.HostJoinOutputDto
import io.thernal.otto.core.protocol.HubsListDto
import io.thernal.otto.core.protocol.InviteOutputDto
import io.thernal.otto.core.protocol.ProtocolJson
import io.thernal.otto.features.commands.api.domain.model.CommandName
import io.thernal.otto.features.commands.api.domain.model.CommandOutcome
import io.thernal.otto.features.commands.api.domain.repository.CommandSharedRepository
import io.thernal.otto.features.people.api.domain.model.Person
import io.thernal.otto.features.people.api.domain.model.PersonRequest
import io.thernal.otto.features.people.impl.data.mapper.toDigest
import io.thernal.otto.features.people.impl.data.mapper.toPerson
import io.thernal.otto.features.people.impl.data.mapper.toPersonRequest
import io.thernal.otto.features.people.impl.data.source.PeopleRemoteDataSource
import io.thernal.otto.features.people.impl.data.source.ProjectKeyLocalDataSource
import io.thernal.otto.features.people.impl.domain.model.Invite
import io.thernal.otto.features.people.impl.domain.model.Joining
import io.thernal.otto.features.people.impl.domain.model.RequestAnswer
import io.thernal.otto.features.people.impl.domain.model.RequestProject
import io.thernal.otto.features.people.impl.domain.repository.PeopleRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException

class PeopleRepositoryImpl(
    private val peopleRemoteDataSource: PeopleRemoteDataSource,
    private val projectKeyLocalDataSource: ProjectKeyLocalDataSource,
    private val commandSharedRepository: CommandSharedRepository,
) : PeopleRepository {
    override fun people(): Flow<List<Person>> {
        return peopleRemoteDataSource.people().map { people ->
            people.map { (id, person) -> person.toPerson(id = id) }.sortedBy(Person::name)
        }
    }

    override fun requests(): Flow<List<PersonRequest>> {
        return peopleRemoteDataSource.requests().map { requests ->
            requests.map { (id, request) -> request.toPersonRequest(id = id) }
                .sortedByDescending(PersonRequest::createdAt)
        }
    }

    override suspend fun invite(macId: String): Invite {
        val key = projectKeyLocalDataSource.projectKey()
            ?: throw Failure(message = "This phone has no Firebase project to invite to")
        val invite = decode(
            serializer = InviteOutputDto.serializer(),
            output = run(macId = macId, name = CommandName.PersonInvite, args = mapOf("apiKey" to key)),
        )
        return Invite(personId = invite.personId, url = invite.url, qr = invite.qr)
    }

    override suspend fun add(person: Person) {
        val _ = run(
            macId = person.macId,
            name = CommandName.PersonAdd,
            args = mapOf(PERSON_ID to person.id, "number" to person.number.orEmpty()),
        )
    }

    override suspend fun remove(person: Person) {
        val _ = run(macId = person.macId, name = CommandName.PersonRemove, args = mapOf(PERSON_ID to person.id))
    }

    override suspend fun stop(
        person: Person,
        command: String,
    ) {
        val _ = run(
            macId = person.macId,
            name = CommandName.PersonStop,
            args = mapOf(PERSON_ID to person.id, "command" to command),
        )
    }

    override suspend fun answer(
        request: PersonRequest,
        answer: RequestAnswer,
        path: String?,
    ) {
        val said = when (answer) {
            RequestAnswer.Once -> "once"
            RequestAnswer.Always -> "always"
            RequestAnswer.No -> "no"
        }
        val args = mapOf("requestId" to request.id, "digest" to request.toDigest(), "answer" to said)
        val _ = run(
            macId = request.macId,
            name = CommandName.RequestAnswer,
            args = args + path?.let { folder -> mapOf("path" to folder) }.orEmpty(),
        )
    }

    override suspend fun projects(macId: String): List<RequestProject> {
        val hubs = decode(
            serializer = HubsListDto.serializer(),
            output = run(macId = macId, name = CommandName.HubsList, args = emptyMap()),
        )
        return hubs.repos
            .filter { repo -> repo.isPresent != false }
            .map { repo -> RequestProject(name = repo.name, path = repo.path) }
    }

    override suspend fun join(
        macId: String,
        link: String,
        name: String,
    ): Joining {
        val joining = decode(
            serializer = HostJoinOutputDto.serializer(),
            output = run(macId = macId, name = CommandName.HostJoin, args = mapOf("link" to link, "name" to name)),
        )
        return Joining(computer = joining.name, number = joining.number)
    }

    private suspend fun run(
        macId: String,
        name: CommandName,
        args: Map<String, String>,
    ): String {
        val error = when (val outcome = commandSharedRepository.run(macId = macId, name = name, args = args)) {
            is CommandOutcome.Done -> return outcome.output.orEmpty()
            is CommandOutcome.Failed -> outcome.error
            is CommandOutcome.Rejected -> outcome.error
            CommandOutcome.Unanswered -> "The computer did not answer"
        }
        throw Failure(message = error)
    }

    private fun <T> decode(
        serializer: KSerializer<T>,
        output: String,
    ): T {
        return try {
            ProtocolJson.decodeFromString(deserializer = serializer, string = output)
        } catch (error: SerializationException) {
            throw Failure(message = "The computer runs an older Otto", cause = error)
        }
    }
}

private const val PERSON_ID = "personId"
