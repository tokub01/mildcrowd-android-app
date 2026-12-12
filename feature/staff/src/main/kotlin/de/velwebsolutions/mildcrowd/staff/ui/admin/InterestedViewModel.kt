package de.velwebsolutions.mildcrowd.staff.ui.admin

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.velwebsolutions.mildcrowd.core.model.Loadable
import de.velwebsolutions.mildcrowd.core.model.failing
import de.velwebsolutions.mildcrowd.core.model.refreshing
import de.velwebsolutions.mildcrowd.staff.api.InterestedEntry
import de.velwebsolutions.mildcrowd.staff.api.InterestedInput
import de.velwebsolutions.mildcrowd.staff.api.InterestedPage
import de.velwebsolutions.mildcrowd.staff.data.StaffRepository
import de.velwebsolutions.mildcrowd.staff.ui.components.apiError
import de.velwebsolutions.mildcrowd.staff.ui.components.attempt
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** „Interessenten“: the first page (views, store links), the shown entries, the view, the search and the edit form. */
data class InterestedUiState(
    val page: Loadable<InterestedPage> = Loadable.Idle,
    val entries: List<InterestedEntry> = emptyList(),
    val hasMore: Boolean = false,
    /** A key of InterestedList::VIEWS; the server's default are the testers waiting for their invitation. */
    val view: String = "test",
    val search: String = "",
    /** The entry whose app and store account are being edited, with the form's values and its field errors. */
    val editing: Int? = null,
    val editPlatform: String = "",
    val editStore: String = "",
    val fieldErrors: Map<String, String> = emptyMap(),
    val message: String? = null,
    val error: String? = null
)

/**
 * Interessenten (like /admin/tester): the start list by view and search, 50 per page, and per entry „Freischalten“,
 * „Bearbeiten“ (app and store account), „Kostenlos“, „Löschen“ and copying the store address. After each change the list
 * loads again, so entries move to their new view and the counts stay right.
 */
@HiltViewModel
class InterestedViewModel @Inject constructor(private val repository: StaffRepository) : ViewModel() {
    private val mutableState = MutableStateFlow(InterestedUiState())
    val state: StateFlow<InterestedUiState> = mutableState.asStateFlow()
    private var pageNumber = 1

    init {
        viewModelScope.launch { load() }
    }

    /** Loads the first page again; a failed first load shows the error page, a failed refresh a snackbar. */
    suspend fun load() {
        mutableState.update { it.copy(page = it.page.refreshing()) }
        val result = attempt { repository.interested(mutableState.value.view, mutableState.value.search) }
        result.onSuccess { page ->
            pageNumber = 1
            mutableState.update { it.copy(page = Loadable.Loaded(page), entries = page.data, hasMore = page.hasMore) }
        }
        result.apiError?.let { failure ->
            mutableState.update {
                it.copy(page = it.page.failing(failure), error = if (it.page.valueOrNull != null) failure.userMessage else it.error)
            }
        }
    }

    /** The next 50. */
    suspend fun loadMore() {
        if (!mutableState.value.hasMore) return
        val result = attempt { repository.interested(mutableState.value.view, mutableState.value.search, pageNumber + 1) }
        result.onSuccess { page ->
            pageNumber += 1
            mutableState.update { state ->
                val known = state.entries.map { it.id }.toSet()
                state.copy(entries = state.entries + page.data.filterNot { it.id in known }, hasMore = page.hasMore)
            }
        }
        result.apiError?.let { failure -> mutableState.update { it.copy(error = failure.userMessage) } }
    }

    /** Another „Ansicht“: the list starts again. */
    suspend fun select(view: String) {
        mutableState.update { it.copy(view = view) }
        load()
    }

    fun search(text: String) = mutableState.update { it.copy(search = text) }

    /** Opens „Bearbeiten“ for one entry with its current app and store account. */
    fun edit(entry: InterestedEntry) = mutableState.update {
        it.copy(
            editing = entry.id,
            editPlatform = entry.platform.orEmpty(),
            editStore = entry.storeEmail.orEmpty(),
            fieldErrors = emptyMap()
        )
    }

    fun editPlatform(platform: String) = mutableState.update { it.copy(editPlatform = platform) }

    fun editStore(store: String) = mutableState.update { it.copy(editStore = store) }

    fun cancelEdit() = mutableState.update { it.copy(editing = null, fieldErrors = emptyMap()) }

    /** „Speichern“ of „Bearbeiten“; invalid values stay in the form with their messages. */
    suspend fun saveEdit() {
        val current = mutableState.value
        val id = current.editing ?: return
        val input = InterestedInput(current.editPlatform.ifEmpty { null }, current.editStore.trim().ifEmpty { null })
        val result = attempt { repository.updateInterested(id, input) }
        result.onSuccess { saved ->
            mutableState.update { it.copy(editing = null, fieldErrors = emptyMap(), message = "${saved.email} ist gespeichert.") }
            load()
        }
        result.apiError?.let { failure ->
            val fields = failure.fieldMessages
            mutableState.update { it.copy(fieldErrors = fields, error = if (fields.isEmpty()) failure.userMessage else it.error) }
        }
    }

    /** „Freischalten“ (or the mail again): how to get the test version. */
    suspend fun invite(entry: InterestedEntry) = change(
        { repository.inviteInterested(entry.id) },
        "${entry.email} ist freigeschaltet; die E-Mail mit dem Weg zur Testversion ist unterwegs."
    )

    /** „Kostenlos freischalten“ or „Kostenlos beenden“. */
    suspend fun toggleFree(entry: InterestedEntry) = change(
        { repository.setInterestedFree(entry.id, !entry.free) },
        if (entry.free) "${entry.email} hat keinen kostenlosen Zugang mehr." else "${entry.email} hat jetzt kostenlosen Zugang."
    )

    /** „Löschen“, after the confirmation. */
    suspend fun delete(entry: InterestedEntry) {
        if (mutableState.value.editing == entry.id) cancelEdit()
        change({ repository.deleteInterested(entry.id) }, "${entry.email} ist von der Liste gelöscht.")
    }

    /**
     * The address „Store-Adresse kopieren“ puts on the clipboard, with the confirmation for the snackbar; the screen
     * writes it to the clipboard, which needs its context.
     */
    fun copied(entry: InterestedEntry): String {
        mutableState.update { it.copy(message = "${entry.addressToCopy} ist kopiert.") }
        return entry.addressToCopy
    }

    /** Hides the error once the snackbar showed it. */
    fun dismissError() = mutableState.update { it.copy(error = null) }

    /** Hides the confirmation once the snackbar showed it. */
    fun dismissMessage() = mutableState.update { it.copy(message = null) }

    /** Runs one change, confirms it and loads the list again; a refusal shows the server's reason. */
    private suspend fun change(action: suspend () -> Any, done: String) {
        val result = attempt { action() }
        result.onSuccess {
            mutableState.update { it.copy(message = done) }
            load()
        }
        result.apiError?.let { failure -> mutableState.update { it.copy(error = failure.userMessage) } }
    }
}
