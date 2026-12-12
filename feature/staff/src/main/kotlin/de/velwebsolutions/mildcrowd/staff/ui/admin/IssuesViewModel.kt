package de.velwebsolutions.mildcrowd.staff.ui.admin

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.velwebsolutions.mildcrowd.core.model.Loadable
import de.velwebsolutions.mildcrowd.core.model.failing
import de.velwebsolutions.mildcrowd.core.model.refreshing
import de.velwebsolutions.mildcrowd.staff.api.IssuePage
import de.velwebsolutions.mildcrowd.staff.api.OperationIssue
import de.velwebsolutions.mildcrowd.staff.data.StaffRepository
import de.velwebsolutions.mildcrowd.staff.ui.components.apiError
import de.velwebsolutions.mildcrowd.staff.ui.components.attempt
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** „Fehler und Probleme“: the first page (open count, webhook), the shown issues and the filter. */
data class IssuesUiState(
    val page: Loadable<IssuePage> = Loadable.Idle,
    val issues: List<OperationIssue> = emptyList(),
    val hasMore: Boolean = false,
    /** „Erledigte zeigen“. */
    val withResolved: Boolean = false,
    /** „Quelle“: a key of OperationIssue::SOURCES, empty for all. */
    val source: String = "",
    val message: String? = null,
    val error: String? = null
)

/**
 * Fehler und Probleme (like /admin/fehler): server errors, Nightwatch issues and app crashes from the stores, open ones
 * first, 50 per page; „Erledigt“ for one or all, then the list loads again so the open count stays right.
 */
@HiltViewModel
class IssuesViewModel @Inject constructor(private val repository: StaffRepository) : ViewModel() {
    private val mutableState = MutableStateFlow(IssuesUiState())
    val state: StateFlow<IssuesUiState> = mutableState.asStateFlow()
    private var pageNumber = 1

    init {
        viewModelScope.launch { load() }
    }

    /** Loads the first page again; a failed first load shows the error page, a failed refresh a snackbar. */
    suspend fun load() {
        mutableState.update { it.copy(page = it.page.refreshing()) }
        val result = attempt { repository.issues(mutableState.value.withResolved, mutableState.value.source) }
        result.onSuccess { page ->
            pageNumber = 1
            mutableState.update { it.copy(page = Loadable.Loaded(page), issues = page.data, hasMore = page.hasMore) }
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
        val result = attempt { repository.issues(mutableState.value.withResolved, mutableState.value.source, pageNumber + 1) }
        result.onSuccess { page ->
            pageNumber += 1
            mutableState.update { it.copy(issues = it.issues + page.data, hasMore = page.hasMore) }
        }
        result.apiError?.let { failure -> mutableState.update { it.copy(error = failure.userMessage) } }
    }

    /** „Erledigte zeigen“ on or off: the list starts again. */
    suspend fun showResolved(show: Boolean) {
        mutableState.update { it.copy(withResolved = show) }
        load()
    }

    /** Another „Quelle“: the list starts again. */
    suspend fun filter(source: String) {
        mutableState.update { it.copy(source = source) }
        load()
    }

    /**
     * The text „Kopieren“ puts on the clipboard for [issues] (one entry, or all shown separated by a line), with the
     * confirmation for the snackbar; the screen writes it to the clipboard, which needs its context.
     */
    fun copied(issues: List<OperationIssue>): String {
        val confirmation =
            if (issues.size == 1) "In die Zwischenablage kopiert." else "${issues.size} Einträge in die Zwischenablage kopiert."
        mutableState.update { it.copy(message = confirmation) }
        return issues.joinToString("\n\n――――――――\n\n") { it.textToCopy }
    }

    /** „Erledigt“ for one issue. */
    suspend fun resolve(id: Int) {
        val result = attempt { repository.resolveIssue(id) }
        result.onSuccess { load() }
        result.apiError?.let { failure -> mutableState.update { it.copy(error = failure.userMessage) } }
    }

    /** „Alle erledigt“, e.g. after a fix was deployed. */
    suspend fun resolveAll() {
        val result = attempt { repository.resolveAllIssues() }
        result.onSuccess { message ->
            mutableState.update { it.copy(message = message) }
            load()
        }
        result.apiError?.let { failure -> mutableState.update { it.copy(error = failure.userMessage) } }
    }

    /** Hides the error once the snackbar showed it. */
    fun dismissError() = mutableState.update { it.copy(error = null) }

    /** Hides the confirmation once the snackbar showed it. */
    fun dismissMessage() = mutableState.update { it.copy(message = null) }
}
