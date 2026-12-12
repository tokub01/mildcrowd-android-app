package de.velwebsolutions.mildcrowd.staff

import android.content.ClipboardManager
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import de.velwebsolutions.mildcrowd.core.model.Loadable
import de.velwebsolutions.mildcrowd.core.network.ApiError
import de.velwebsolutions.mildcrowd.core.network.MildcrowdJson
import de.velwebsolutions.mildcrowd.staff.api.InterestedEntry
import de.velwebsolutions.mildcrowd.staff.api.InterestedFilter
import de.velwebsolutions.mildcrowd.staff.api.InterestedPage
import de.velwebsolutions.mildcrowd.staff.ui.admin.InterestedScreen
import de.velwebsolutions.mildcrowd.staff.ui.admin.InterestedViewModel
import de.velwebsolutions.mildcrowd.testing.MainDispatcherRule
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** „Interessenten“ (web: Admin → Interessenten): the view model on a fake repository. */
class InterestedStateTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val repository = FakeStaffRepository()

    @Test
    fun `loads a view, searches, edits with field errors, unlocks, frees and deletes`() = runTest {
        val viewModel = InterestedViewModel(repository)
        assertEquals("interested 1 test", repository.calls.last())
        assertEquals(2, viewModel.state.value.entries.size)

        viewModel.select("unbestaetigt")
        assertEquals("interested 1 unbestaetigt", repository.calls.last())
        viewModel.search("mia")
        viewModel.load()
        assertEquals("interested 1 unbestaetigt mia", repository.calls.last())

        val (lena, mia) = Decoded.interested.data
        viewModel.edit(mia)
        assertEquals(8, viewModel.state.value.editing)
        viewModel.editPlatform("android")
        viewModel.editStore(" mia@gmail.tld ")
        repository.interestedAction = FakeStaffRepository.invalid("store_email" to "Bitte gib eine gültige Store-Adresse ein.")
        viewModel.saveEdit()
        assertEquals("Bitte gib eine gültige Store-Adresse ein.", viewModel.state.value.fieldErrors["store_email"])
        assertEquals("the form stays open", 8, viewModel.state.value.editing)

        repository.interestedAction = Result.success(lena)
        viewModel.saveEdit()
        assertTrue(repository.calls.contains("update interested 8 android mia@gmail.tld"))
        assertNull(viewModel.state.value.editing)

        viewModel.invite(lena)
        assertEquals(
            "lena@example.tld ist freigeschaltet; die E-Mail mit dem Weg zur Testversion ist unterwegs.",
            viewModel.state.value.message
        )
        viewModel.toggleFree(mia)
        assertTrue(repository.calls.contains("free 8 false"))
        assertEquals("mia@example.tld hat keinen kostenlosen Zugang mehr.", viewModel.state.value.message)
        viewModel.delete(mia)
        assertTrue(repository.calls.contains("delete interested 8"))

        val refusal = "Nur bestätigte Anmeldungen können eingeladen werden."
        repository.interestedAction = Result.failure(ApiError.Validation(refusal, emptyMap()))
        viewModel.invite(mia)
        assertEquals(refusal, viewModel.state.value.error)

        assertEquals("lena.apple@example.tld", viewModel.copied(lena))
        assertEquals("mia@example.tld", viewModel.copied(mia))
    }

    @Test
    fun `pages on, reports failures and clears its messages`() = runTest {
        repository.interested = Result.success(Decoded.interested.copy(meta = Decoded.interested.meta.copy(lastPage = 2)))
        val viewModel = InterestedViewModel(repository)
        assertTrue(viewModel.state.value.hasMore)
        viewModel.loadMore()
        assertEquals("interested 2 test", repository.calls.last())
        assertEquals("an entry already shown is not shown twice", 2, viewModel.state.value.entries.size)

        repository.interested = FakeStaffRepository.failure()
        viewModel.loadMore()
        viewModel.load()
        assertTrue(viewModel.state.value.error != null)
        viewModel.dismissError()
        assertNull(viewModel.state.value.error)

        repository.interested = Result.success(Decoded.interested)
        viewModel.load()
        viewModel.loadMore()
        assertEquals("no next page, no request", "interested 1 test", repository.calls.last())
        viewModel.copied(Decoded.interested.data.first())
        viewModel.dismissMessage()
        assertNull(viewModel.state.value.message)

        viewModel.edit(Decoded.interested.data.first())
        viewModel.cancelEdit()
        viewModel.saveEdit()
        assertNull("nothing to save without an open form", viewModel.state.value.editing)
        viewModel.edit(Decoded.interested.data.first())
        viewModel.delete(Decoded.interested.data.last())
        assertEquals("deleting another entry keeps the form open", 7, viewModel.state.value.editing)
        viewModel.editPlatform("")
        viewModel.editStore("  ")
        viewModel.saveEdit()
        assertTrue(repository.calls.contains("update interested 7 null null"))
        viewModel.edit(Decoded.interested.data.first())
        viewModel.delete(Decoded.interested.data.first())
        assertNull("deleting the edited entry closes the form", viewModel.state.value.editing)
    }

    @Test
    fun `a failed first load shows the error page, a failed save without fields the toast`() = runTest {
        repository.interested = FakeStaffRepository.failure("Offline")
        val viewModel = InterestedViewModel(repository)
        assertTrue(viewModel.state.value.page is Loadable.Failed)
        assertNull("the error page says it", viewModel.state.value.error)

        repository.interested = Result.success(Decoded.interested)
        viewModel.load()
        viewModel.edit(Decoded.interested.data.first())
        repository.interestedAction = FakeStaffRepository.failure("Offline")
        viewModel.saveEdit()
        assertEquals("Offline", viewModel.state.value.error)
        assertTrue(viewModel.state.value.fieldErrors.isEmpty())
    }

    @Test
    fun `a page reads back as it was written`() {
        val json = MildcrowdJson.snake.encodeToString(InterestedPage.serializer(), Decoded.interested)
        assertEquals(Decoded.interested, MildcrowdJson.snake.decodeFromString(InterestedPage.serializer(), json))
        val entry = Decoded.interested.data.first()
        val entryJson = MildcrowdJson.snake.encodeToString(InterestedEntry.serializer(), entry)
        assertEquals(entry, MildcrowdJson.snake.decodeFromString(InterestedEntry.serializer(), entryJson))
        val view = Decoded.interested.meta.views.first()
        val bare = InterestedEntry(id = 1, email = "neu@example.tld")
        assertEquals("neu@example.tld", bare.addressToCopy)
        assertTrue(!bare.tester && !bare.free && !bare.canInvite)
        assertEquals(0, InterestedFilter("alle", "Alle").count)
        assertEquals(3, InterestedFilter("alle", "Alle", 3).count)
        val viewJson = MildcrowdJson.snake.encodeToString(InterestedFilter.serializer(), view)
        assertEquals(view, MildcrowdJson.snake.decodeFromString(InterestedFilter.serializer(), viewJson))
    }
}

/** „Interessenten“ on screen, with a Roborazzi screenshot. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class InterestedUiTest {
    @get:Rule
    val compose = createComposeRule()

    private val ui = StaffUiHarness(compose)
    private val repository = FakeStaffRepository()

    @Test
    fun `shows everyone with their state, copies the store address and asks before deleting`() {
        val viewModel = InterestedViewModel(repository)
        ui.show { InterestedScreen(viewModel) }
        compose.onNodeWithText("lena@example.tld").assertIsDisplayed()
        compose.onNodeWithText("Testet: iPhone").assertIsDisplayed()
        compose.onNodeWithText("Freischalten geht erst, wenn die Person ihre Adresse bestätigt hat.")
            .performScrollTo()
            .assertIsDisplayed()
        compose.onNodeWithTag("interested.invite.7").assertExists()
        compose.onNodeWithTag("interested.invite.8").assertDoesNotExist()
        ui.shot("interested")

        compose.onNodeWithText("App Store Connect: TestFlight").performScrollTo().performClick()
        assertEquals(listOf("https://appstoreconnect.apple.com/apps/1/testflight/ios"), ui.web)

        compose.onNodeWithTag("interested.copy.7").performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        val clipboard = ui.context.getSystemService(ClipboardManager::class.java)
        assertEquals("lena.apple@example.tld", clipboard.primaryClip?.getItemAt(0)?.text.toString())

        compose.onNodeWithText("Play Console").performScrollTo().performClick()
        assertEquals("https://play.google.com/console/", ui.web.last())

        compose.onNodeWithTag("interested.view").performScrollTo().performClick()
        compose.onNodeWithText("Unbestätigt (1)").performClick()
        compose.waitForIdle()
        assertTrue(repository.calls.contains("interested 1 unbestaetigt"))
        compose.onAllNodes(hasSetTextAction())[0].performScrollTo().performTextInput("lena")
        compose.onAllNodes(hasSetTextAction())[0].performImeAction()
        compose.onNodeWithTag("interested.search.go").performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        assertTrue(repository.calls.contains("interested 1 unbestaetigt lena"))

        compose.onNodeWithTag("interested.invite.7").performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        compose.onNodeWithTag("interested.free.7").performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        assertTrue(repository.calls.containsAll(listOf("invite 7", "free 7 true")))

        compose.onNodeWithTag("interested.edit.7").performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        compose.onNodeWithTag("interested.edit.platform").performScrollTo().performClick()
        compose.onNodeWithText("Android").performClick()
        compose.onAllNodes(hasSetTextAction())[1].performScrollTo().performTextClearance()
        compose.onAllNodes(hasSetTextAction())[1].performTextInput("g@gmail.tld")
        compose.onNodeWithTag("interested.edit.save").performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        assertTrue(repository.calls.contains("update interested 7 android g@gmail.tld"))
        compose.onNodeWithTag("interested.edit.7").performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        compose.onNodeWithText("Abbrechen").performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        compose.onNodeWithTag("interested.edit.save").assertDoesNotExist()

        compose.onNodeWithTag("interested.delete.8").performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        compose.onNodeWithText("mia@example.tld von der Liste löschen?").assertIsDisplayed()
        compose.onNodeWithTag("interested.delete.confirm").performClick()
        compose.waitForIdle()
        assertTrue(repository.calls.contains("delete interested 8"))
    }

    @Test
    fun `an entry with news only asks to choose an app first, and an empty view says so`() {
        val confirmedAt = Decoded.interested.data.first().confirmedAt
        val newsOnly = Decoded.interested.data.last().copy(id = 12, confirmedAt = confirmedAt)
        // Unlocked before, with an app whose label the server did not send.
        val unlocked = Decoded.interested.data.first().copy(id = 13, platformLabel = null, invitedAt = confirmedAt)
        repository.interested = Result.success(
            InterestedPage(listOf(newsOnly, unlocked), InterestedPage.Meta(playConsoleUrl = "https://play.google.com/console/"))
        )
        val viewModel = InterestedViewModel(repository)
        ui.show { InterestedScreen(viewModel) }
        compose.onNodeWithText("Zum Freischalten erst über „Bearbeiten“ die App wählen.").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("interested.view").assertDoesNotExist()
        compose.onNodeWithText("E-Mail erneut schicken").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Testet: ").assertExists()
        compose.onNodeWithText("App Store Connect: TestFlight").assertDoesNotExist()

        repository.interested = Result.success(InterestedPage(emptyList()))
        compose.onNodeWithTag("interested.search.go").performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        compose.onNodeWithText("Niemand in dieser Ansicht.").performScrollTo().assertIsDisplayed()
    }
}
