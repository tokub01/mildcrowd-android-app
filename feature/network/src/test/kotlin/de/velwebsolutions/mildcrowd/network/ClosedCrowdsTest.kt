package de.velwebsolutions.mildcrowd.network

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import de.velwebsolutions.mildcrowd.core.network.MildcrowdJson
import de.velwebsolutions.mildcrowd.design.navigation.LocalNavigator
import de.velwebsolutions.mildcrowd.design.navigation.Navigator
import de.velwebsolutions.mildcrowd.design.theme.MildcrowdTheme
import de.velwebsolutions.mildcrowd.network.api.CrowdInput
import de.velwebsolutions.mildcrowd.network.api.CrowdInvitationLink
import de.velwebsolutions.mildcrowd.network.api.CrowdSummary
import de.velwebsolutions.mildcrowd.network.api.Post
import de.velwebsolutions.mildcrowd.network.ui.components.metaParts
import de.velwebsolutions.mildcrowd.network.ui.crowds.CrowdDetailScreen
import de.velwebsolutions.mildcrowd.network.ui.crowds.CrowdFormScreen
import de.velwebsolutions.mildcrowd.network.ui.crowds.CrowdFormViewModel
import de.velwebsolutions.mildcrowd.network.ui.crowds.CrowdViewModel
import de.velwebsolutions.mildcrowd.network.ui.crowds.crowdDetail
import de.velwebsolutions.mildcrowd.testing.MainDispatcherRule
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Geschlossene Crowds (docs/mildcrowd-network.md on the web): listed for everyone, read only by members, joined only with
 * the hosts' invitation link; hosts share and renew the link and take members out; Posts of members who left stay, marked.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h4000dp")
class ClosedCrowdsTest {
    @get:Rule val main = MainDispatcherRule()

    @get:Rule val compose = createComposeRule()

    private val navigator = Navigator()
    private val models = ViewModelKeeper()
    private var screen by mutableStateOf<@Composable () -> Unit>({})
    private val members = """{"data":{"members":[],"hidden_members":0,"own_list_audience":null}}"""

    private fun detail(member: Boolean) =
        """{"data": {"crowd": {"id": 2, "slug": "team", "name": "Team Nord", "description": "Unser Raum.", "color": "spring",
        |"visibility": "members", "banner_url": null, "members_count": 7, "role": ${if (member) "\"member\"" else "null"},
        |"invite_only": true}, "url": "http://localhost/crowds/team", "house_rules": [], "hosts": [], "is_member": $member,
        |"is_host": false, "can_follow": false, "can_post": $member, "content_visible": $member}}
        """.trimMargin()

    private val editForm =
        """{"data": {"crowd": {"id": 2, "slug": "team", "name": "Team Nord", "invite_only": true}, "house_rules": "",
        |"members": [{"id": 1, "username": "mira", "display_name": "Mira Sol", "role": "host", "role_label": "Gastgeber:in"},
        |{"id": 3, "username": "aylin", "display_name": "Aylin Demir", "role": "member", "role_label": "Mitglied"}],
        |"options": {"visibilities": [], "colors": []}, "invitation_url": "http://localhost/crowds/team/einladung/old"}}
        """.trimMargin()

    @After
    fun clear() {
        models.clear()
        NetworkSignals.confirmation.value = null
    }

    private fun show(content: @Composable () -> Unit) {
        screen = content
        compose.setContent { MildcrowdTheme { CompositionLocalProvider(LocalNavigator provides navigator) { screen() } } }
    }

    private fun switchTo(content: @Composable () -> Unit) {
        screen = content
        compose.waitForIdle()
    }

    private fun waitFor(text: String) =
        compose.settle { compose.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty() }

    private fun scrollTo(tag: String) = compose.onNodeWithTag("network.page").performScrollToNode(hasTestTag(tag))

    @Test
    fun outsidersSeeThatItExistsAndJoinOnlyWithTheLink() {
        val network = StubbedNetwork(
            stub("GET", "network/crowds/team", detail(member = false)),
            stub("GET", "network/crowds/team/posts", pageJson()),
            stub("POST", "network/crowds/team/join", """{"message":"Du bist jetzt in der Crowd Team Nord."}"""),
            stub("DELETE", "network/crowds/team/follow", """{"message":"Du bist nicht mehr in der Crowd."}""")
        )
        val visitor = models.keep(CrowdViewModel("team", network.repository))
        show { CrowdDetailScreen("team", visitor) }
        waitFor("Beitritt nur mit Einladung")
        compose.onNodeWithText("GESCHLOSSENE CROWD").assertExists()
        compose.onNodeWithTag("crowd.closedNote").assertExists()
        compose.onNodeWithTag("crowd.follow").assertDoesNotExist()
        compose.onNodeWithTag("crowd.join").assertDoesNotExist()

        val invited = models.keep(CrowdViewModel("team", network.repository))
        switchTo { CrowdDetailScreen("team", invited, invitation = "Ab12Cd34") }
        waitFor("Du bist eingeladen")
        network.add("GET", "network/crowds/team", json = detail(member = true))
        network.add("GET", "network/crowds/team/members", json = members)
        compose.onNodeWithTag("crowd.join").performClick()
        compose.settle { invited.detail.value.valueOrNull?.isMember == true }
        assertTrue(network.last("network/crowds/team/join").body!!.contains("\"token\":\"Ab12Cd34\""))
        compose.onNodeWithTag("crowd.closedNote").assertDoesNotExist()

        compose.onNodeWithTag("crowd.unfollow").performClick()
        waitFor("Zurück kommst du nur mit einer neuen Einladung")
        compose.onNodeWithTag("dialog.confirm").performClick()
        compose.settle { network.transport.requests.any { it.request.method == "DELETE" && it.path == "network/crowds/team/follow" } }
    }

    @Test
    fun anOutdatedInvitationLinkIsExplained() = runTest {
        val network = StubbedNetwork(
            stub("POST", "network/crowds/team/join", """{"message":"Dieser Einladungslink gilt nicht mehr."}""", status = 422)
        )
        val model = models.keep(CrowdViewModel("team", network.repository))
        model.join("alt")
        assertEquals("Dieser Einladungslink gilt nicht mehr.", model.error.value?.userMessage)
        assertTrue(network.transport.requests.none { it.request.method == "GET" })
    }

    @Test
    fun hostsShareAndRenewTheLinkAndTakeMembersOut() {
        val network = StubbedNetwork(
            stub("GET", "network/crowds/team/edit", editForm),
            stub(
                "POST",
                "network/crowds/team/invitation",
                """{"message":"Der Einladungslink ist neu.","data":{"invitation_url":"http://localhost/crowds/team/einladung/new"}}"""
            ),
            stub("DELETE", "network/crowds/team/members/3", """{"message":"Das Mitglied ist nicht mehr in der Crowd."}""")
        )
        val form = models.keep(CrowdFormViewModel("team", network.repository))
        show { CrowdFormScreen("team", form) }
        compose.settle { form.state.value.edit != null }
        assertTrue(form.state.value.input.inviteOnly)
        compose.onNodeWithTag("crowdForm.closed").assertExists()
        compose.onNodeWithTag("crowdForm.inviteOnly").assertDoesNotExist()
        scrollTo("crowdForm.invitationUrl")
        compose.onNodeWithText("http://localhost/crowds/team/einladung/old").assertExists()
        compose.onNodeWithTag("crowdForm.shareInvitation").performClick()
        compose.onNodeWithText("Kopieren").performClick()
        compose.onNodeWithTag("crowdForm.renewInvitation").performClick()
        waitFor("http://localhost/crowds/team/einladung/new")
        assertEquals("Der Einladungslink ist neu.", form.status.value)
        // The confirmation lies over the page until it is dismissed.
        form.dismissStatus()
        compose.waitForIdle()

        scrollTo("crowdForm.remove.3")
        compose.onNodeWithTag("crowdForm.remove.1").assertDoesNotExist()
        compose.onNodeWithTag("crowdForm.remove.3").performClick()
        waitFor("Aylin Demir aus der Crowd nehmen?")
        compose.onNodeWithTag("dialog.confirm").performClick()
        compose.settle { form.status.value == "Das Mitglied ist nicht mehr in der Crowd." }
    }

    @Test
    fun foundingAClosedCrowdSendsTheChoice() {
        val network = StubbedNetwork(stub("GET", "network/crowds", Fixtures.crowds))
        val form = models.keep(CrowdFormViewModel(null, network.repository))
        show { CrowdFormScreen(null, form) }
        compose.settle { form.state.value.options != null }
        compose.onNodeWithTag("network.page").performScrollToNode(hasTestTag("crowdForm.inviteOnly"))
        compose.onNodeWithTag("crowdForm.inviteOnly").performClick()
        assertTrue(form.state.value.input.inviteOnly)
        assertEquals("1", form.state.value.input.fields.first { it.first == "invite_only" }.second)
        assertEquals("0", CrowdInput("Offen").fields.first { it.first == "invite_only" }.second)
        assertTrue(CrowdInput("Zu", inviteOnly = true).update.inviteOnly)
        val link = MildcrowdJson.snake.decodeFromString(CrowdInvitationLink.serializer(), """{"invitation_url":"http://localhost/x"}""")
        assertEquals(CrowdInvitationLink("http://localhost/x"), link)
    }

    @Test
    fun withoutAnEditedCrowdOrAnAnswerNothingChanges() = runTest {
        val founding = models.keep(CrowdFormViewModel(null, StubbedNetwork().repository))
        founding.removeMember(3)
        founding.renewInvitation()
        assertNull(founding.status.value)

        val network = StubbedNetwork(
            stub(
                "POST",
                "network/crowds/team/invitation",
                """{"message":"Der Einladungslink ist neu.","data":{"invitation_url":"http://localhost/crowds/team/einladung/new"}}"""
            ),
            stub("DELETE", "network/crowds/team/members/3", """{"message":"Gastgeber:innen treten zuerst zurück."}""", status = 422)
        )
        val unloaded = models.keep(CrowdFormViewModel("team", network.repository))
        unloaded.renewInvitation()
        assertNull(unloaded.state.value.edit)
        assertEquals("Der Einladungslink ist neu.", unloaded.status.value)
        unloaded.removeMember(3)
        assertEquals("Gastgeber:innen treten zuerst zurück.", unloaded.error.value?.userMessage)

        network.add("POST", "network/crowds/team/invitation", 422, """{"message":"Nur geschlossene Crowds haben einen Einladungslink."}""")
        unloaded.renewInvitation()
        assertEquals("Nur geschlossene Crowds haben einen Einladungslink.", unloaded.error.value?.userMessage)
    }

    @Test
    fun postsOfMembersWhoLeftAreMarkedAndListsSayClosed() {
        val left = decodePost(postJson(7)).copy(crowd = Post.CrowdRef("team", "Team Nord", "spring"), authorLeftCrowd = true)
        assertTrue("hat die Crowd verlassen" in metaParts(left, isDetail = false) {}.map { it.text })
        assertFalse("hat die Crowd verlassen" in metaParts(left.copy(authorLeftCrowd = false), isDetail = false) {}.map { it.text })

        val closed = CrowdSummary(2, "team", "Team Nord", membersCount = 7, inviteOnly = true)
        assertEquals("Geschlossen · 7 Mitglieder", crowdDetail(closed))
        assertEquals("7 Mitglieder", crowdDetail(closed.copy(inviteOnly = false)))
    }
}
