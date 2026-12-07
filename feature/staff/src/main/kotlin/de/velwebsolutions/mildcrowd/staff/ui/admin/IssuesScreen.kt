package de.velwebsolutions.mildcrowd.staff.ui.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.velwebsolutions.mildcrowd.design.components.AsyncMildcrowdButton
import de.velwebsolutions.mildcrowd.design.components.Eyebrow
import de.velwebsolutions.mildcrowd.design.components.MildcrowdButton
import de.velwebsolutions.mildcrowd.design.components.MildcrowdButtonKind
import de.velwebsolutions.mildcrowd.design.components.MildcrowdScreen
import de.velwebsolutions.mildcrowd.design.components.SectionCard
import de.velwebsolutions.mildcrowd.design.components.SettingToggle
import de.velwebsolutions.mildcrowd.design.navigation.LocalNavigator
import de.velwebsolutions.mildcrowd.design.navigation.WebRoute
import de.velwebsolutions.mildcrowd.design.theme.MildcrowdColors
import de.velwebsolutions.mildcrowd.design.theme.MildcrowdType
import de.velwebsolutions.mildcrowd.staff.api.OperationIssue
import de.velwebsolutions.mildcrowd.staff.ui.components.LoadMoreButton
import de.velwebsolutions.mildcrowd.staff.ui.components.StaffDate
import de.velwebsolutions.mildcrowd.staff.ui.components.StaffLoadable
import de.velwebsolutions.mildcrowd.staff.ui.components.StaffPage
import de.velwebsolutions.mildcrowd.staff.ui.components.StaffTitle
import de.velwebsolutions.mildcrowd.staff.ui.retry
import kotlinx.coroutines.launch

/** The web shows at most this much of a message in the list (livewire.admin.issues, `Str::limit(…, 600)`). */
private const val MESSAGE_PREVIEW = 600

/** Fehler und Probleme (web: livewire.admin.issues): server errors, Nightwatch issues and app crashes, open first. */
@Composable
fun IssuesScreen(viewModel: IssuesViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    IssuesContent(
        state,
        viewModel.retry(viewModel::load),
        viewModel::loadMore,
        viewModel::showResolved,
        viewModel::resolve,
        viewModel::resolveAll,
        viewModel::dismissMessage,
        viewModel::dismissError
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
    onDismissMessage: () -> Unit = {},
    onDismissError: () -> Unit = {}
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
                        "Jeder unerwartete Serverfehler, jedes Problem aus Laravel Nightwatch und jeder App-Absturz, den Apple " +
                            "oder Google melden, offene zuerst. Neue Einträge kommen sofort per E-Mail.",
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
                    SettingToggle(
                        "Erledigte zeigen",
                        state.withResolved,
                        { scope.launch { onShowResolved(it) } },
                        Modifier.testTag("issues.resolved")
                    )
                    if (page.meta.open > 0) {
                        AsyncMildcrowdButton(
                            "Alle erledigt",
                            onResolveAll,
                            Modifier.testTag("issues.resolve-all"),
                            kind = MildcrowdButtonKind.Secondary,
                            fullWidth = false
                        )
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
                        IssueRow(issue, onResolve)
                    }
                }
                if (state.hasMore) LoadMoreButton("Weitere laden", onLoadMore, Modifier.testTag("issues.more"))
            }
        }
    }
}

/** One entry: title, source, kind, count and times, message, place, link and „Erledigt“. */
@Composable
private fun IssueRow(issue: OperationIssue, onResolve: suspend (Int) -> Unit) {
    val navigator = LocalNavigator.current
    val open = issue.resolvedAt == null
    Column(Modifier.testTag("issues.item.${issue.id}"), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            "${if (open) "✕" else "✓"} ${issue.title}",
            style = MildcrowdType.BodyBold,
            color = if (open) MildcrowdColors.Danger else MildcrowdColors.Ink2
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
            Text(
                if (message.length > MESSAGE_PREVIEW) message.take(MESSAGE_PREVIEW) + "…" else message,
                style = MildcrowdType.Small,
                color = MildcrowdColors.Night
            )
        }
        issue.location?.let { Text(it, style = MildcrowdType.Caption, color = MildcrowdColors.Ink2) }
        issue.path?.let { Text("Aufruf: $it", style = MildcrowdType.Caption, color = MildcrowdColors.Ink2) }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                    kind = MildcrowdButtonKind.Secondary,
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
