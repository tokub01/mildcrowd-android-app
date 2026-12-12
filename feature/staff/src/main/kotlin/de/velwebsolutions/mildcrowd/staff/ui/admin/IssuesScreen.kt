package de.velwebsolutions.mildcrowd.staff.ui.admin

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.velwebsolutions.mildcrowd.design.components.AsyncMildcrowdButton
import de.velwebsolutions.mildcrowd.design.components.Eyebrow
import de.velwebsolutions.mildcrowd.design.components.MildcrowdButton
import de.velwebsolutions.mildcrowd.design.components.MildcrowdButtonKind
import de.velwebsolutions.mildcrowd.design.components.MildcrowdScreen
import de.velwebsolutions.mildcrowd.design.components.MildcrowdTextButton
import de.velwebsolutions.mildcrowd.design.components.SectionCard
import de.velwebsolutions.mildcrowd.design.components.SettingToggle
import de.velwebsolutions.mildcrowd.design.navigation.LocalNavigator
import de.velwebsolutions.mildcrowd.design.navigation.WebRoute
import de.velwebsolutions.mildcrowd.design.theme.MildcrowdColors
import de.velwebsolutions.mildcrowd.design.theme.MildcrowdType
import de.velwebsolutions.mildcrowd.staff.api.Labelled
import de.velwebsolutions.mildcrowd.staff.api.OperationIssue
import de.velwebsolutions.mildcrowd.staff.ui.components.LoadMoreButton
import de.velwebsolutions.mildcrowd.staff.ui.components.OptionPicker
import de.velwebsolutions.mildcrowd.staff.ui.components.Sharing
import de.velwebsolutions.mildcrowd.staff.ui.components.StaffDate
import de.velwebsolutions.mildcrowd.staff.ui.components.StaffLoadable
import de.velwebsolutions.mildcrowd.staff.ui.components.StaffPage
import de.velwebsolutions.mildcrowd.staff.ui.components.StaffTitle
import de.velwebsolutions.mildcrowd.staff.ui.retry
import kotlinx.coroutines.launch

/** The web shows this much of a message first (livewire.admin.issues); the rest opens on request. */
private const val MESSAGE_PREVIEW = 600

/**
 * Fehler und Probleme (web: livewire.admin.issues): server errors, Nightwatch issues and app crashes, open first,
 * filtered by „Quelle“; each entry, or all shown, can be copied as plain text („Kopieren“).
 */
@Composable
fun IssuesScreen(viewModel: IssuesViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    IssuesContent(
        state,
        viewModel.retry(viewModel::load),
        viewModel::loadMore,
        viewModel::showResolved,
        viewModel::resolve,
        viewModel::resolveAll,
        onCopy = { issues -> Sharing.copyText(context, "Fehler", viewModel.copied(issues)) },
        onDismissMessage = viewModel::dismissMessage,
        onDismissError = viewModel::dismissError,
        onFilter = viewModel::filter
    )
}

/** The page without its view model, for the app and for tests. */
@Composable
fun IssuesContent(
    state: IssuesUiState,
    onRefresh: suspend () -> Unit,
    onLoadMore: suspend () -> Unit,
    onShowResolved: suspend (Boolean) -> Unit,
    onResolve: suspend (Int) -> Unit,
    onResolveAll: suspend () -> Unit,
    onCopy: (List<OperationIssue>) -> Unit,
    onDismissMessage: () -> Unit,
    onDismissError: () -> Unit,
    onFilter: suspend (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    MildcrowdScreen(
        "Fehler",
        message = state.message,
        error = state.error,
        onDismissMessage = onDismissMessage,
        onDismissError = onDismissError
    ) {
        StaffLoadable(state.page, onRefresh) { page ->
            StaffPage(onRefresh) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Eyebrow("Admin")
                    StaffTitle("Fehler und Probleme")
                    Text(
                        "Jeder unerwartete Serverfehler, jedes Problem aus Laravel Nightwatch, jeder Fehler aus den Test-Apps und " +
                            "jeder App-Absturz, den Apple oder Google melden, offene zuerst. Neue Einträge kommen sofort per E-Mail.",
                        style = MildcrowdType.Small,
                        color = MildcrowdColors.Ink2
                    )
                    if (!page.meta.webhookSet) {
                        Text(
                            "Der Nightwatch-Webhook ist aus: MILDCROWD_NIGHTWATCH_WEBHOOK_SECRET setzen.",
                            style = MildcrowdType.SmallBold,
                            color = MildcrowdColors.Danger
                        )
                    }
                }
                SectionCard(if (page.meta.open == 0) "Nichts offen" else "${page.meta.open} offen") {
                    if (page.meta.sources.isNotEmpty()) {
                        OptionPicker(
                            "Quelle",
                            listOf(Labelled("", "Alle Quellen (${page.meta.open} offen)")) +
                                page.meta.sources.map { Labelled(it.value, "${it.label} (${it.open} offen)") },
                            state.source,
                            { source -> scope.launch { onFilter(source) } },
                            Modifier.testTag("issues.source")
                        )
                    }
                    SettingToggle(
                        "Erledigte zeigen",
                        state.withResolved,
                        { scope.launch { onShowResolved(it) } },
                        Modifier.testTag("issues.resolved")
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (state.issues.isNotEmpty()) {
                            MildcrowdButton(
                                if (state.issues.size == 1) "Eintrag kopieren" else "Alle ${state.issues.size} kopieren",
                                { onCopy(state.issues) },
                                Modifier.testTag("issues.copy-all"),
                                kind = MildcrowdButtonKind.Secondary,
                                fullWidth = false
                            )
                        }
                        if (page.meta.open > 0) {
                            AsyncMildcrowdButton(
                                "Alle erledigt",
                                onResolveAll,
                                Modifier.testTag("issues.resolve-all"),
                                kind = MildcrowdButtonKind.Secondary,
                                fullWidth = false
                            )
                        }
                    }
                    if (state.issues.isEmpty()) {
                        Text(
                            if (state.withResolved) "Noch keine Einträge." else "Keine offenen Fehler oder Probleme.",
                            style = MildcrowdType.Body,
                            color = MildcrowdColors.Ink2
                        )
                    }
                    state.issues.forEach { issue ->
                        HorizontalDivider(color = MildcrowdColors.PaperLine)
                        IssueRow(issue, { onCopy(listOf(issue)) }, onResolve)
                    }
                }
                if (state.hasMore) LoadMoreButton("Weitere laden", onLoadMore, Modifier.testTag("issues.more"))
            }
        }
    }
}

/**
 * One entry: title, source, kind, count and times, message (long ones open in full on request), place, and the buttons
 * „Kopieren“, the link to its source and „Erledigt“.
 */
@Composable
private fun IssueRow(issue: OperationIssue, onCopy: () -> Unit, onResolve: suspend (Int) -> Unit) {
    val navigator = LocalNavigator.current
    val open = issue.resolvedAt == null
    var wholeMessage by rememberSaveable(issue.id) { mutableStateOf(false) }
    Column(Modifier.testTag("issues.item.${issue.id}"), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        val stateLabel = if (open) "Offen" else "Erledigt"
        Text(
            "${if (open) "✕" else "✓"} ${issue.title}",
            style = MildcrowdType.BodyBold,
            color = if (open) MildcrowdColors.Danger else MildcrowdColors.Ink2,
            modifier = Modifier.semantics {
                heading()
                contentDescription = "$stateLabel: ${issue.title}"
            }
        )
        Text(
            listOfNotNull(
                issue.sourceLabel,
                issue.kindLabel,
                issue.environment,
                "${issue.occurrences}×",
                "zuletzt ${StaffDate.short(issue.lastSeenAt)}" +
                    if (issue.occurrences > 1) ", zuerst ${StaffDate.short(issue.firstSeenAt)}" else ""
            ).joinToString(" · "),
            style = MildcrowdType.Caption,
            color = MildcrowdColors.Ink2
        )
        issue.message?.let { message ->
            val long = message.length > MESSAGE_PREVIEW
            SelectionContainer {
                Text(
                    if (long && !wholeMessage) message.take(MESSAGE_PREVIEW) + "…" else message,
                    style = MildcrowdType.Small.copy(fontFamily = FontFamily.Monospace),
                    color = MildcrowdColors.Night,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MildcrowdColors.Sand, RoundedCornerShape(12.dp))
                        .padding(10.dp)
                )
            }
            if (long) {
                MildcrowdTextButton(
                    if (wholeMessage) "Gekürzt zeigen" else "Ganze Meldung zeigen",
                    { wholeMessage = !wholeMessage },
                    Modifier.testTag("issues.whole.${issue.id}")
                )
            }
        }
        issue.location?.let { Text("Ort: $it", style = MildcrowdType.Caption, color = MildcrowdColors.Ink2) }
        issue.path?.let { Text("Aufruf: $it", style = MildcrowdType.Caption, color = MildcrowdColors.Ink2) }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            MildcrowdButton(
                "Kopieren",
                onCopy,
                Modifier
                    .testTag("issues.copy.${issue.id}")
                    .semantics { contentDescription = "Kopieren: ${issue.title}" },
                kind = MildcrowdButtonKind.Secondary,
                fullWidth = false
            )
            val url = issue.url
            if (url != null) {
                MildcrowdButton(
                    issue.linkLabel ?: "Öffnen",
                    { navigator.open(WebRoute(url)) },
                    kind = MildcrowdButtonKind.Secondary,
                    fullWidth = false
                )
            }
            if (open) {
                AsyncMildcrowdButton(
                    "Erledigt",
                    { onResolve(issue.id) },
                    Modifier.testTag("issues.resolve.${issue.id}"),
                    kind = MildcrowdButtonKind.Primary,
                    fullWidth = false
                )
            } else {
                Text(
                    "erledigt ${StaffDate.short(issue.resolvedAt)}",
                    style = MildcrowdType.Caption,
                    color = MildcrowdColors.Ink2,
                    modifier = Modifier.align(Alignment.CenterVertically)
                )
            }
        }
    }
}
