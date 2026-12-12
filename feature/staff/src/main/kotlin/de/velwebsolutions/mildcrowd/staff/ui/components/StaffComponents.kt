package de.velwebsolutions.mildcrowd.staff.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Euro
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.GppMaybe
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.ManageAccounts
import androidx.compose.material.icons.outlined.PanTool
import androidx.compose.material.icons.outlined.RadioButtonChecked
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import de.velwebsolutions.mildcrowd.core.format.GermanTime
import de.velwebsolutions.mildcrowd.core.model.Loadable
import de.velwebsolutions.mildcrowd.core.network.ApiError
import de.velwebsolutions.mildcrowd.design.components.AsyncMildcrowdButton
import de.velwebsolutions.mildcrowd.design.components.EmptyStateView
import de.velwebsolutions.mildcrowd.design.components.FieldError
import de.velwebsolutions.mildcrowd.design.components.LoadableView
import de.velwebsolutions.mildcrowd.design.components.MildcrowdButton
import de.velwebsolutions.mildcrowd.design.components.MildcrowdButtonKind
import de.velwebsolutions.mildcrowd.design.components.pressable
import de.velwebsolutions.mildcrowd.design.navigation.AccountRoute
import de.velwebsolutions.mildcrowd.design.navigation.AppRoute
import de.velwebsolutions.mildcrowd.design.navigation.DeepLink
import de.velwebsolutions.mildcrowd.design.navigation.LocalNavigator
import de.velwebsolutions.mildcrowd.design.navigation.Navigator
import de.velwebsolutions.mildcrowd.design.navigation.StaffRoute
import de.velwebsolutions.mildcrowd.design.navigation.WebRoute
import de.velwebsolutions.mildcrowd.design.theme.MildcrowdColors
import de.velwebsolutions.mildcrowd.design.theme.MildcrowdRadius
import de.velwebsolutions.mildcrowd.design.theme.MildcrowdType
import de.velwebsolutions.mildcrowd.staff.api.Labelled
import de.velwebsolutions.mildcrowd.staff.api.StatTile
import java.time.Instant
import kotlinx.coroutines.launch

/** Date formats of the staff pages, always in German time like the web (`d.m.Y H:i` in Europe/Berlin). */
object StaffDate {
    /** "22.10.2026 13:37". */
    fun short(instant: Instant?): String = instant?.let { GermanTime.format(it, "dd.MM.yyyy HH:mm") } ?: "–"

    /** "22.10.2026, 13:37 Uhr" (Sperren, Datenpannen). */
    fun withUhr(instant: Instant?): String = instant?.let(GermanTime::dayAndTime) ?: "–"

    /** "22. Okt. 2026, 13:37" (Zahlungen). */
    fun medium(instant: Instant?): String = instant?.let { GermanTime.format(it, "d. MMM yyyy, HH:mm") } ?: "–"

    /** A date as the web's `datetime-local` value in German time ("2026-11-01T10:00"). */
    fun localInput(instant: Instant): String = GermanTime.format(instant, "yyyy-MM-dd'T'HH:mm")

    /** "3. Aug." for the week chart. */
    fun dayMonth(instant: Instant): String = GermanTime.format(instant, "d. MMM")

    /** A calendar day the server sends as "2026-12-05" written like the web, "05.12."; anything else stays as it is. */
    fun isoDay(day: String): String {
        val parts = day.split("-")
        return if (parts.size == 3) "${parts[2]}.${parts[1]}." else day
    }
}

/**
 * A waiting-time state (`ok`, `soon`, `overdue`) as the web colours it. Since 6 November 2026 no lock waits for a
 * decision any more (a lock is always a human decision with a duration), so no screen shows it at the moment.
 */
object DeadlineLook {
    /** The banner colour for a waiting time state. */
    fun background(state: String?): Color = when (state) {
        "overdue" -> MildcrowdColors.Sun.copy(alpha = 0.35f)
        "soon" -> MildcrowdColors.Sun.copy(alpha = 0.2f)
        else -> MildcrowdColors.Dune
    }

    /** The text colour for a waiting time state. */
    fun foreground(state: String?): Color = if (state == "overdue") MildcrowdColors.Danger else MildcrowdColors.Night
}

/** The pages of the web's staff navigation. */
enum class StaffArea(val key: String, val title: String, val icon: ImageVector, val route: StaffRoute) {
    Suspensions("suspensions", "Sperren", Icons.Outlined.Lock, StaffRoute.Suspensions),
    Roles("roles", "Rollen", Icons.Outlined.ManageAccounts, StaffRoute.Roles),
    Admin("admin", "Statistik", Icons.Outlined.BarChart, StaffRoute.AdminDashboard),
    Interested("interested", "Interessenten", Icons.Outlined.Groups, StaffRoute.AdminInterested),
    Ideas("ideas", "Ideen", Icons.Outlined.Lightbulb, StaffRoute.AdminIdeas),
    Payments("payments", "Zahlungen", Icons.Outlined.Euro, StaffRoute.AdminPayments),
    Breaches("breaches", "Datenpannen", Icons.Outlined.GppMaybe, StaffRoute.AdminBreaches),
    System("system", "System", Icons.Outlined.Dns, StaffRoute.AdminSystem),
    Issues("issues", "Fehler", Icons.Outlined.BugReport, StaffRoute.AdminIssues)
    ;

    companion object {
        /** The admin pages, listed on the moderation start page and on the statistics. */
        val adminPages = listOf(Interested, Ideas, Payments, Breaches, Issues, System)
    }
}

/** Links to staff pages, one row each. */
@Composable
fun StaffAreaLinks(areas: List<StaffArea>) {
    val navigator = LocalNavigator.current
    Column {
        areas.forEach { area ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 44.dp)
                    .pressable({ navigator.open(area.route) })
                    .testTag("staff.nav.${area.key}"),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(area.icon, contentDescription = null, tint = MildcrowdColors.Night, modifier = Modifier.size(20.dp))
                Text(area.title, style = MildcrowdType.BodyBold, color = MildcrowdColors.Night)
                Box(Modifier.weight(1f))
                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = MildcrowdColors.Muted)
            }
        }
    }
}

/**
 * A grid of statistic tiles (value and label), like `x-network.stat`. A tile with a page opens it like the web's link:
 * an app screen when the app has one, otherwise the website.
 */
@Composable
fun TileGrid(tiles: List<StatTile>) {
    val navigator = LocalNavigator.current
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        tiles.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { tile ->
                    val link = tile.url
                    Column(
                        Modifier
                            .weight(1f)
                            .then(if (link == null) Modifier else Modifier.opening(link, navigator).testTag("tile.${tile.label}"))
                            .defaultMinSize(minHeight = 78.dp)
                            .background(MildcrowdColors.Paper, RoundedCornerShape(MildcrowdRadius.S.dp))
                            .padding(14.dp)
                            .semantics(mergeDescendants = true) {},
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(tile.value, style = MildcrowdType.heading(24), color = MildcrowdColors.Night, maxLines = 1)
                        Text(
                            if (link ==
                                null
                            ) {
                                tile.label
                            } else {
                                "${tile.label} ›"
                            },
                            style = MildcrowdType.Caption,
                            color = MildcrowdColors.Ink2
                        )
                    }
                }
                if (row.size == 1) Box(Modifier.weight(1f))
            }
        }
    }
}

/** A label/value row of a definition list. */
@Composable
fun FactRow(label: String, value: String) {
    Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MildcrowdType.SmallBold, color = MildcrowdColors.Ink)
        SelectionContainer { Text(value, style = MildcrowdType.Body, color = MildcrowdColors.Ink) }
    }
}

/** A radio list (the web's radio fieldsets): one selectable row per option. */
@Composable
fun RadioList(legend: String, options: List<Labelled>, selection: String, onSelect: (String) -> Unit, tag: String, error: String? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(legend, style = MildcrowdType.BodyBold, color = MildcrowdColors.Ink, modifier = Modifier.semantics { heading() })
        options.forEach { option ->
            val selected = selection == option.value
            Row(
                Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 44.dp)
                    .pressable({ onSelect(option.value) })
                    .semantics { this.selected = selected }
                    .testTag("$tag.${option.value}"),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    if (selected) Icons.Outlined.RadioButtonChecked else Icons.Outlined.RadioButtonUnchecked,
                    contentDescription = null,
                    tint = MildcrowdColors.Night
                )
                Text(option.label, style = MildcrowdType.Body, color = MildcrowdColors.Ink)
            }
        }
        if (error != null) FieldError(error)
    }
}

/**
 * Loads a screen and shows the web's states: spinner, error with retry, and the staff gate – "not allowed" and the
 * two-factor requirement with a way to the settings (the web redirects there with the same message).
 */
@Composable
fun <T> StaffLoadable(state: Loadable<T>, onRetry: suspend () -> Unit, content: @Composable (T) -> Unit) {
    val error = (state as? Loadable.Failed)?.error
    when {
        // The API answers both refusals with 403; only the two-factor one names it (EnsureStaff::TWO_FACTOR_REQUIRED).
        error is ApiError.Forbidden && error.serverMessage.contains("Zwei-Faktor") -> {
            val navigator = LocalNavigator.current
            EmptyStateView("Zwei-Faktor-Anmeldung nötig", message = error.serverMessage, icon = Icons.Outlined.Security) {
                MildcrowdButton(
                    "Zu den Einstellungen",
                    { navigator.open(AccountRoute.Settings) },
                    Modifier.testTag("staff.twofactor.settings"),
                    fullWidth = false
                )
            }
        }

        error is ApiError.Forbidden -> EmptyStateView("Kein Zugang", message = error.userMessage, icon = Icons.Outlined.PanTool)

        else -> LoadableView(state, onRetry, content = content)
    }
}

/** Where a link of the staff pages leads: a Mildcrowd page in the app, anything else in the in-app browser. */
internal fun linkRoute(url: String): AppRoute = DeepLink.route(url) ?: WebRoute(url)

/** Taps open [url] (built outside composition, so Compose does not memoize the click with extra branches). */
private fun Modifier.opening(url: String, navigator: Navigator): Modifier = pressable({ navigator.open(linkRoute(url)) })

/** Opens a link of the staff pages: Mildcrowd links in the app, others in the in-app browser. */
@Composable
fun LinkText(url: String) {
    val navigator = LocalNavigator.current
    Text(
        url,
        style = MildcrowdType.Small.copy(textDecoration = TextDecoration.Underline),
        color = MildcrowdColors.Night,
        modifier = Modifier.opening(url, navigator)
    )
}

/**
 * A Material expandable row (iOS `DisclosureGroup`): the title with an expand arrow; the content shows while it is
 * open. TalkBack reads it as a button with its state.
 */
@Composable
fun Disclosure(title: String, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 44.dp)
                .pressable({ expanded = !expanded })
                .semantics(mergeDescendants = true) {
                    role = Role.Button
                    stateDescription = if (expanded) "Ausgeklappt" else "Eingeklappt"
                },
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(title, style = MildcrowdType.SmallBold, color = MildcrowdColors.Night, modifier = Modifier.weight(1f))
            Icon(
                if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                contentDescription = null,
                tint = MildcrowdColors.Night
            )
        }
        if (expanded) content()
    }
}

/** "**Regel:** Text" – a bold lead-in followed by plain text. */
fun boldLead(lead: String, text: String): AnnotatedString = buildAnnotatedString {
    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(lead) }
    append(text)
}

/** The page title of a staff screen (display font, a heading for TalkBack). */
@Composable
fun StaffTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MildcrowdType.display(), color = MildcrowdColors.Night, modifier = modifier.semantics { heading() })
}

/** A section heading. */
@Composable
fun StaffHeading(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MildcrowdType.heading(), color = MildcrowdColors.Night, modifier = modifier.semantics { heading() })
}

/** A paper box with a border (cards of the queue, breaches, the Mollie panel). */
fun Modifier.staffBox(border: Color = MildcrowdColors.PaperLine, width: Int = 1, radius: Int = MildcrowdRadius.S): Modifier {
    val shape = RoundedCornerShape(radius.dp)
    return fillMaxWidth().background(MildcrowdColors.Paper, shape).border(width.dp, border, shape)
}

/**
 * "Weitere … laden" below a list with more pages (queue, roles, payments): the next page comes when it is asked for. A
 * staff page is one scrolling column that composes all of its content at once, so a loader at the end of a list would
 * start by itself and fetch every page – every account with its address on "Rollen", every payment.
 */
@Composable
fun LoadMoreButton(label: String, onLoadMore: suspend () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        AsyncMildcrowdButton(label, onLoadMore, kind = MildcrowdButtonKind.Secondary, fullWidth = false)
    }
}

/** The scrolling page of the staff screens (padding 16, at most 760 wide) with pull-to-refresh. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StaffPage(onRefresh: suspend () -> Unit, spacing: Int = 18, content: @Composable ColumnScope.() -> Unit) {
    val scope = rememberCoroutineScope()
    var refreshing by remember { mutableStateOf(false) }
    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = {
            scope.launch {
                refreshing = true
                try {
                    onRefresh()
                } finally {
                    refreshing = false
                }
            }
        }
    ) {
        Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier.widthIn(max = 760.dp).fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(spacing.dp),
                content = content
            )
        }
    }
}
