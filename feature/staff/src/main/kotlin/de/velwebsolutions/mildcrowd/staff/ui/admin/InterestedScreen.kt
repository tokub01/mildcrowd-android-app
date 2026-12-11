package de.velwebsolutions.mildcrowd.staff.ui.admin

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.velwebsolutions.mildcrowd.design.components.AsyncMildcrowdButton
import de.velwebsolutions.mildcrowd.design.components.Eyebrow
import de.velwebsolutions.mildcrowd.design.components.FieldError
import de.velwebsolutions.mildcrowd.design.components.MildcrowdButton
import de.velwebsolutions.mildcrowd.design.components.MildcrowdButtonKind
import de.velwebsolutions.mildcrowd.design.components.MildcrowdKeyboard
import de.velwebsolutions.mildcrowd.design.components.MildcrowdScreen
import de.velwebsolutions.mildcrowd.design.components.MildcrowdTextField
import de.velwebsolutions.mildcrowd.design.components.Pill
import de.velwebsolutions.mildcrowd.design.components.PillTone
import de.velwebsolutions.mildcrowd.design.components.SectionCard
import de.velwebsolutions.mildcrowd.design.navigation.LocalNavigator
import de.velwebsolutions.mildcrowd.design.navigation.WebRoute
import de.velwebsolutions.mildcrowd.design.theme.MildcrowdColors
import de.velwebsolutions.mildcrowd.design.theme.MildcrowdType
import de.velwebsolutions.mildcrowd.staff.api.InterestedEntry
import de.velwebsolutions.mildcrowd.staff.api.Labelled
import de.velwebsolutions.mildcrowd.staff.ui.components.ConfirmDialog
import de.velwebsolutions.mildcrowd.staff.ui.components.LoadMoreButton
import de.velwebsolutions.mildcrowd.staff.ui.components.OptionPicker
import de.velwebsolutions.mildcrowd.staff.ui.components.Sharing
import de.velwebsolutions.mildcrowd.staff.ui.components.StaffDate
import de.velwebsolutions.mildcrowd.staff.ui.components.StaffLoadable
import de.velwebsolutions.mildcrowd.staff.ui.components.StaffPage
import de.velwebsolutions.mildcrowd.staff.ui.components.StaffTitle
import de.velwebsolutions.mildcrowd.staff.ui.retry
import kotlinx.coroutines.launch

/** The app choices of „Bearbeiten“, as WaitlistEntry::PLATFORMS; "" is news only. */
private val PLATFORMS = listOf(Labelled("", "Keine (nur Neuigkeiten)"), Labelled("ios", "iPhone"), Labelled("android", "Android"))

/** What the page does for one entry; the screen binds it to [InterestedViewModel], tests to fakes. */
data class InterestedActions(
    val onView: suspend (String) -> Unit = {},
    val onSearchChange: (String) -> Unit = {},
    val onSearch: suspend () -> Unit = {},
    val onEdit: (InterestedEntry) -> Unit = {},
    val onEditPlatform: (String) -> Unit = {},
    val onEditStore: (String) -> Unit = {},
    val onCancelEdit: () -> Unit = {},
    val onSaveEdit: suspend () -> Unit = {},
    val onInvite: suspend (InterestedEntry) -> Unit = {},
    val onToggleFree: suspend (InterestedEntry) -> Unit = {},
    val onDelete: suspend (InterestedEntry) -> Unit = {},
    val onCopy: (InterestedEntry) -> Unit = {}
)

/**
 * Interessenten (web: livewire.admin.testers): everyone on the start list by view and search, and per entry what an
 * admin does to let them test the apps.
 */
@Composable
fun InterestedScreen(viewModel: InterestedViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    InterestedContent(
        state,
        viewModel.retry(viewModel::load),
        viewModel::loadMore,
        InterestedActions(
            onView = viewModel::select,
            onSearchChange = viewModel::search,
            onSearch = viewModel::load,
            onEdit = viewModel::edit,
            onEditPlatform = viewModel::editPlatform,
            onEditStore = viewModel::editStore,
            onCancelEdit = viewModel::cancelEdit,
            onSaveEdit = viewModel::saveEdit,
            onInvite = viewModel::invite,
            onToggleFree = viewModel::toggleFree,
            onDelete = viewModel::delete,
            onCopy = { entry -> Sharing.copyText(context, "Store-Adresse", viewModel.copied(entry)) }
        ),
        viewModel::dismissMessage,
        viewModel::dismissError
    )
}

/** The page without its view model, for the app and for tests. */
@Composable
fun InterestedContent(
    state: InterestedUiState,
    onRefresh: suspend () -> Unit,
    onLoadMore: suspend () -> Unit,
    actions: InterestedActions = InterestedActions(),
    onDismissMessage: () -> Unit = {},
    onDismissError: () -> Unit = {}
) {
    val scope = rememberCoroutineScope()
    val navigator = LocalNavigator.current
    var deleting by remember { mutableStateOf<InterestedEntry?>(null) }
    MildcrowdScreen(
        "Interessenten",
        message = state.message,
        error = state.error,
        onDismissMessage = onDismissMessage,
        onDismissError = onDismissError
    ) {
        StaffLoadable(state.page, onRefresh) { page ->
            StaffPage(onRefresh) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Eyebrow("Admin")
                    StaffTitle("Interessenten")
                    Text(
                        "So schaltest du jemanden für die App frei: Store-Adresse kopieren und zuerst eintragen – iPhone " +
                            "in App Store Connect → TestFlight, Android in der Play Console → Test → Tester und unter " +
                            "Lizenztests. Dann „Freischalten“: die Person bekommt die E-Mail, wie sie an die Testversion " +
                            "kommt. Wer nur Neuigkeiten wollte, bekommt über „Bearbeiten“ erst eine App.",
                        style = MildcrowdType.Small,
                        color = MildcrowdColors.Ink2
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        page.meta.testflightUrl?.let { url ->
                            MildcrowdButton(
                                "App Store Connect: TestFlight",
                                { navigator.open(WebRoute(url)) },
                                kind = MildcrowdButtonKind.Secondary,
                                fullWidth = false
                            )
                        }
                        page.meta.playConsoleUrl?.let { url ->
                            MildcrowdButton(
                                "Play Console",
                                { navigator.open(WebRoute(url)) },
                                kind = MildcrowdButtonKind.Secondary,
                                fullWidth = false
                            )
                        }
                    }
                }
                val current = page.meta.views.firstOrNull { it.value == state.view }
                SectionCard(current?.let { "${it.label} (${it.count})" } ?: "Interessenten") {
                    if (page.meta.views.isNotEmpty()) {
                        OptionPicker(
                            "Ansicht",
                            page.meta.views.map { Labelled(it.value, "${it.label} (${it.count})") },
                            state.view,
                            { view -> scope.launch { actions.onView(view) } },
                            Modifier.testTag("interested.view")
                        )
                    }
                    MildcrowdTextField(
                        "Suche",
                        state.search,
                        actions.onSearchChange,
                        Modifier.testTag("interested.search"),
                        hint = "E-Mail oder Store-Konto",
                        keyboardOptions = MildcrowdKeyboard.Email.copy(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { scope.launch { actions.onSearch() } })
                    )
                    AsyncMildcrowdButton(
                        "Suchen",
                        actions.onSearch,
                        Modifier.testTag("interested.search.go"),
                        kind = MildcrowdButtonKind.Secondary,
                        fullWidth = false
                    )
                    if (state.entries.isEmpty()) {
                        Text("Niemand in dieser Ansicht.", style = MildcrowdType.Body, color = MildcrowdColors.Ink2)
                    }
                    state.entries.forEach { entry ->
                        HorizontalDivider(color = MildcrowdColors.PaperLine)
                        InterestedRow(entry, state, actions, onDelete = { deleting = entry })
                    }
                }
                if (state.hasMore) LoadMoreButton("Weitere laden", onLoadMore, Modifier.testTag("interested.more"))
            }
        }
    }
    deleting?.let { entry ->
        ConfirmDialog(
            "${entry.email} von der Liste löschen?",
            "Löschen",
            { scope.launch { actions.onDelete(entry) } },
            { deleting = null },
            message = "Das lässt sich nicht rückgängig machen.",
            destructive = true,
            confirmTag = "interested.delete.confirm"
        )
    }
}

/** One entry: address, app and state, the facts, the form „Bearbeiten“ while open, and the actions. */
@Composable
private fun InterestedRow(entry: InterestedEntry, state: InterestedUiState, actions: InterestedActions, onDelete: () -> Unit) {
    val confirmed = entry.confirmedAt != null
    Column(Modifier.testTag("interested.item.${entry.id}"), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SelectionContainer {
            Text(entry.email, style = MildcrowdType.BodyBold, color = MildcrowdColors.Night, modifier = Modifier.semantics { heading() })
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Pill(if (entry.tester) "Testet: ${entry.platformLabel.orEmpty()}" else "Nur Neuigkeiten")
            if (!confirmed) Pill("unbestätigt", tone = PillTone.Sun)
            if (entry.invitedAt != null) Pill("freigeschaltet", tone = PillTone.Sand)
            if (entry.free) Pill("kostenlos", tone = PillTone.Sand)
        }
        SelectionContainer { Text(facts(entry), style = MildcrowdType.Caption, color = MildcrowdColors.Ink2) }
        if (state.editing == entry.id) EditForm(state, actions)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (entry.canInvite) {
                val label = if (entry.invitedAt == null) "Freischalten" else "E-Mail erneut schicken"
                AsyncMildcrowdButton(
                    label,
                    { actions.onInvite(entry) },
                    Modifier
                        .testTag("interested.invite.${entry.id}")
                        .semantics { contentDescription = "$label: ${entry.email}" },
                    kind = if (entry.invitedAt == null) MildcrowdButtonKind.Primary else MildcrowdButtonKind.Secondary,
                    fullWidth = false
                )
            }
            val copyLabel = if (entry.storeEmail == null) "Adresse kopieren" else "Store-Adresse kopieren"
            MildcrowdButton(
                copyLabel,
                { actions.onCopy(entry) },
                Modifier
                    .testTag("interested.copy.${entry.id}")
                    .semantics { contentDescription = "$copyLabel: ${entry.email}" },
                kind = MildcrowdButtonKind.Secondary,
                fullWidth = false
            )
            if (state.editing != entry.id) {
                MildcrowdButton(
                    "Bearbeiten",
                    { actions.onEdit(entry) },
                    Modifier
                        .testTag("interested.edit.${entry.id}")
                        .semantics { contentDescription = "Bearbeiten: ${entry.email}" },
                    kind = MildcrowdButtonKind.Secondary,
                    fullWidth = false
                )
            }
            val freeLabel = if (entry.free) "Kostenlos beenden" else "Kostenlos freischalten"
            AsyncMildcrowdButton(
                freeLabel,
                { actions.onToggleFree(entry) },
                Modifier
                    .testTag("interested.free.${entry.id}")
                    .semantics { contentDescription = "$freeLabel: ${entry.email}" },
                kind = MildcrowdButtonKind.Secondary,
                fullWidth = false
            )
            MildcrowdButton(
                "Löschen",
                onDelete,
                Modifier
                    .testTag("interested.delete.${entry.id}")
                    .semantics { contentDescription = "Löschen: ${entry.email}" },
                kind = MildcrowdButtonKind.Secondary,
                fullWidth = false
            )
        }
        if (!confirmed) {
            Text(
                "Freischalten geht erst, wenn die Person ihre Adresse bestätigt hat.",
                style = MildcrowdType.Caption,
                color = MildcrowdColors.Ink2
            )
        } else if (!entry.tester) {
            Text("Zum Freischalten erst über „Bearbeiten“ die App wählen.", style = MildcrowdType.Caption, color = MildcrowdColors.Ink2)
        }
    }
}

/** „Bearbeiten“: app and store account with the server's field errors. */
@Composable
private fun EditForm(state: InterestedUiState, actions: InterestedActions) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(MildcrowdColors.Dune, RoundedCornerShape(16.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        OptionPicker("App", PLATFORMS, state.editPlatform, actions.onEditPlatform, Modifier.testTag("interested.edit.platform"))
        state.fieldErrors["platform"]?.let { FieldError(it) }
        MildcrowdTextField(
            "Store-Konto (Apple-ID oder Google-Konto)",
            state.editStore,
            actions.onEditStore,
            Modifier.testTag("interested.edit.store"),
            error = state.fieldErrors["store_email"],
            keyboardOptions = MildcrowdKeyboard.Email
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            AsyncMildcrowdButton(
                "Speichern",
                actions.onSaveEdit,
                Modifier.testTag("interested.edit.save"),
                kind = MildcrowdButtonKind.Primary,
                fullWidth = false
            )
            MildcrowdButton("Abbrechen", actions.onCancelEdit, kind = MildcrowdButtonKind.Secondary, fullWidth = false)
        }
    }
}

/** "angemeldet 08.12.2026 10:00 · bestätigt … · Store-Konto: … · Gruppe: … · Konto @lena". */
private fun facts(entry: InterestedEntry): String = listOfNotNull(
    "angemeldet ${StaffDate.short(entry.createdAt)}",
    if (entry.confirmedAt == null) "noch nicht bestätigt" else "bestätigt ${StaffDate.short(entry.confirmedAt)}",
    entry.invitedAt?.let { "freigeschaltet ${StaffDate.short(it)}" },
    entry.storeEmail?.let { "Store-Konto: $it" },
    entry.group?.let { "Gruppe: $it" },
    entry.username?.let { "Konto @$it" } ?: "noch kein Konto"
).joinToString(" · ")
