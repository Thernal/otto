package io.thernal.otto.features.people.impl.presentation.view

import androidx.compose.runtime.rememberUpdatedState
import io.thernal.otto.core.designsystem.testing.PhoneShots
import io.thernal.otto.features.people.api.domain.model.PersonRequestState
import io.thernal.otto.features.people.impl.domain.model.Invite
import io.thernal.otto.features.people.impl.domain.model.Joining
import io.thernal.otto.features.people.impl.presentation.preview.PreviewPerson
import io.thernal.otto.features.people.impl.presentation.preview.PreviewRequest
import io.thernal.otto.features.people.impl.presentation.view.answer.AnswerContent
import io.thernal.otto.features.people.impl.presentation.view.answer.contract.AnswerState
import io.thernal.otto.features.people.impl.presentation.view.invite.InviteContent
import io.thernal.otto.features.people.impl.presentation.view.invite.contract.InviteState
import io.thernal.otto.features.people.impl.presentation.view.join.JoinContent
import io.thernal.otto.features.people.impl.presentation.view.join.contract.JoinState
import io.thernal.otto.features.people.impl.presentation.view.person.PersonContent
import io.thernal.otto.features.people.impl.presentation.view.person.contract.PersonState
import io.thernal.otto.features.people.impl.presentation.view.person.model.AskedItem
import io.thernal.otto.features.sessions.api.domain.model.Mac
import kotlin.test.Test
import kotlinx.collections.immutable.persistentListOf

/** The people's pages as a phone draws them, for a look beside the design; see [PhoneShots]. */
class PeopleShotTest {
    private val shots = PhoneShots()

    @Test
    fun `a request, and one with much in it`() {
        val state = AnswerState(isLoaded = true, request = PreviewRequest, path = "~/Projects/Shopfront")
        val long = PreviewRequest.copy(
            person = "Maximiliana Konstantinopoulou",
            command = "build-shopfront-for-the-testers",
            params = PreviewRequest.params + mapOf(
                "branch" to "release/2026-12-checkout-rounding-in-multi-currency-carts",
                "notes" to "The testers need the rounding fix before Friday, with the version bumped",
            ),
        )
        shoot("request", state)
        shoot("request-long", state.copy(request = long))
        shoot("request-always", state.copy(isAskingAlways = true))
        shoot(
            "request-failed",
            state.copy(request = long.copy(state = PersonRequestState.Failed, error = "2 tests failed")),
        )
    }

    private fun shoot(
        name: String,
        state: AnswerState,
    ) {
        shots.shoot(name) {
            AnswerContent(state = rememberUpdatedState(state), onIntent = {}, onAgent = { _, _ -> }, onBack = {})
        }
    }

    @Test
    fun `a person in, and one who asks`() {
        val asked = persistentListOf(
            AskedItem("r1", "build-shopfront", PersonRequestState.Done, error = null, at = "09:12"),
            AskedItem("r2", "test-shopfront", PersonRequestState.Failed, error = "2 tests failed", at = "Yesterday"),
            AskedItem("r3", "clean-branches", PersonRequestState.Refused, error = null, at = "Yesterday"),
        )
        val states = mapOf(
            "person" to PersonState(isLoaded = true, person = PreviewPerson, asked = asked),
            "match" to PersonState(isLoaded = true, person = PreviewPerson.copy(isIn = false, number = "472916")),
        )
        states.forEach { (name, state) ->
            shots.shoot(name) {
                PersonContent(state = rememberUpdatedState(state), onIntent = {}, onRequest = {}, onBack = {})
            }
        }
    }

    @Test
    fun `an invitation, and taking one`() {
        val rows = List(
            33,
        ) { y -> (0 until 33).joinToString(separator = "") { x -> "${(x * 7 + y * 13 + x * y) % 2}" } }
        val invite = Invite(personId = "person-1", url = "otto://join", qr = rows)
        shots.shoot("invite") {
            InviteContent(
                state = rememberUpdatedState(InviteState(isLoaded = true, invite = invite)),
                onIntent = {},
                onShare = {},
                onBack = {},
            )
        }
        val computers = persistentListOf(
            Mac(id = "m1", name = "Work-Mac", aliases = emptyMap(), lastSeenAt = 0),
            Mac(id = "m2", name = "Home-Mac", aliases = emptyMap(), lastSeenAt = 0),
        )
        val joining = Joining(computer = "Home-Mac", number = "472916")
        val states = mapOf(
            "join" to JoinState(computers = computers, macId = "m1"),
            "join-match" to JoinState(joining = joining),
        )
        states.forEach { (name, state) ->
            shots.shoot(name) { JoinContent(state = rememberUpdatedState(state), onIntent = {}, onBack = {}) }
        }
    }
}
