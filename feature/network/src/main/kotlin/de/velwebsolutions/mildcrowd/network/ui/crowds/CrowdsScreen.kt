package de.velwebsolutions.mildcrowd.network.ui.crowds

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.velwebsolutions.mildcrowd.design.components.AuthorizedImage
import de.velwebsolutions.mildcrowd.design.components.AvatarTint
import de.velwebsolutions.mildcrowd.design.components.DashedNote
import de.velwebsolutions.mildcrowd.design.components.Eyebrow
import de.velwebsolutions.mildcrowd.design.components.LoadableView
import de.velwebsolutions.mildcrowd.design.components.MildcrowdButton
import de.velwebsolutions.mildcrowd.design.components.MildcrowdButtonKind
import de.velwebsolutions.mildcrowd.design.components.MildcrowdKeyboard
import de.velwebsolutions.mildcrowd.design.components.MildcrowdScreen
import de.velwebsolutions.mildcrowd.design.components.MildcrowdTextField
import de.velwebsolutions.mildcrowd.design.components.pressable
import de.velwebsolutions.mildcrowd.design.navigation.LocalNavigator
import de.velwebsolutions.mildcrowd.design.navigation.NetworkRoute
import de.velwebsolutions.mildcrowd.design.theme.MildcrowdColors
import de.velwebsolutions.mildcrowd.design.theme.MildcrowdRadius
import de.velwebsolutions.mildcrowd.design.theme.MildcrowdType
import de.velwebsolutions.mildcrowd.network.api.CrowdDirectory
import de.velwebsolutions.mildcrowd.network.api.CrowdSummary
import de.velwebsolutions.mildcrowd.network.ui.components.ButtonFlow
import de.velwebsolutions.mildcrowd.network.ui.components.CrowdMark
import de.velwebsolutions.mildcrowd.network.ui.components.NetworkPage
import de.velwebsolutions.mildcrowd.network.ui.components.OnNightButton
import de.velwebsolutions.mildcrowd.network.ui.components.OnNightKind
import de.velwebsolutions.mildcrowd.network.ui.components.SectionTitle
import de.velwebsolutions.mildcrowd.network.ui.components.block
import de.velwebsolutions.mildcrowd.network.ui.components.membersLabel
import de.velwebsolutions.mildcrowd.network.ui.retry
import kotlinx.coroutines.delay

/**
 * "Crowds" (/app/crowds), the same sections as the web and iOS: the own crowds as rows, a search, the largest and the
 * newest crowds as cards and every other crowd A–Z in pages of 20 ("Weitere laden"); "Crowd eröffnen" for members who
 * may write. A new search starts 300 ms after the last keystroke.
 *
 * Try it: open the Crowds tab, type part of a name or a city into "Crowd suchen".
 * Tests: NetworkScreensTest ("the crowds overview …"), ScreenFlowsTest.
 */
@Composable
fun CrowdsScreen(viewModel: CrowdsViewModel = hiltViewModel<CrowdsViewModel>()) {
    val directory by viewModel.directory.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val crowdList by viewModel.list.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.loadIfNeeded() }
    LaunchedEffect(query) {
        if (!viewModel.list.value.loaded) return@LaunchedEffect
        delay(SEARCH_DELAY_MS)
        viewModel.search()
    }
    MildcrowdScreen(title = "Crowds", error = error?.userMessage, onDismissError = viewModel::dismissError) {
        LoadableView(directory, onRetry = viewModel.retry(viewModel::load)) { list ->
            NetworkPage(onRefresh = viewModel::load) {
                crowdsContent(list, crowdList, query, viewModel::setQuery) { viewModel.launch { viewModel.loadMore() } }
            }
        }
    }
}

private const val SEARCH_DELAY_MS = 300L

/** The longest search the server takes (CrowdDirectory::MAX_QUERY on the web). */
private const val MAX_QUERY = 60

/** The overview's page; [crowdList] is the A–Z list or the hits for [query]. */
fun LazyListScope.crowdsContent(
    list: CrowdDirectory,
    crowdList: CrowdList = CrowdList(),
    query: String = "",
    onQuery: (String) -> Unit = {},
    onMore: () -> Unit = {}
) {
    block("header") {
        val navigator = LocalNavigator.current
        Column(
            Modifier.fillMaxWidth().background(MildcrowdColors.Night, RoundedCornerShape(MildcrowdRadius.L.dp)).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Eyebrow("Crowds", onNight = true)
            Text(
                "Räume für das, was dich interessiert",
                style = MildcrowdType.display(26),
                color = MildcrowdColors.OnNight,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                "Themenräume mit Gastgeber:innen und eigenen Hausregeln. Einer Crowd folgst du wie einem Menschen – dann kannst du dort auch schreiben.",
                style = MildcrowdType.Body,
                color = MildcrowdColors.OnNight2
            )
            ButtonFlow {
                if (list.canCreate) {
                    MildcrowdButton(
                        "Crowd eröffnen",
                        { navigator.open(NetworkRoute.CreateCrowd) },
                        kind = MildcrowdButtonKind.Accent,
                        fullWidth = false,
                        modifier = Modifier.testTag("crowds.create")
                    )
                }
                OnNightButton(
                    "Karte",
                    onClick = { navigator.open(NetworkRoute.CrowdMap()) },
                    modifier = Modifier.testTag("crowds.map"),
                    kind = OnNightKind.Outline
                )
            }
        }
    }
    block("mine.title") { SectionTitle("Deine Crowds") }
    if (list.mine.isEmpty()) block("mine.empty") { DashedNote("Du folgst noch keiner Crowd. Such dir unten eine aus.") }
    list.mine.forEach { crowd -> block("mine.${crowd.id}") { CrowdRow(crowd) } }

    block("search") {
        MildcrowdTextField(
            "Crowd suchen",
            query,
            onQuery,
            Modifier.testTag("crowds.search"),
            prompt = "Name, Thema oder Ort",
            keyboardOptions = MildcrowdKeyboard.NoCapitalization,
            maxLength = MAX_QUERY
        )
    }

    val searching = query.isNotBlank()
    if (!searching) {
        cards("popular", "Beliebt", list.highlights)
        cards("newest", "Neu", list.newest)
    }

    block("all.title") { SectionTitle(if (searching) "Treffer" else allTitle(list.total)) }
    if (crowdList.loaded && crowdList.crowds.isEmpty()) {
        val empty = if (crowdList.isSearch) {
            "Keine Crowd passt zu deiner Suche. Vielleicht gründest du sie?"
        } else {
            "Noch keine weiteren Crowds."
        }
        block("all.empty") { DashedNote(empty) }
    }
    crowdList.crowds.forEach { crowd -> block("all.${crowd.id}") { CrowdRow(crowd) } }
    if (crowdList.nextCursor != null) {
        block("all.more") {
            MildcrowdButton(
                "Weitere laden",
                onMore,
                Modifier.testTag("crowds.more"),
                kind = MildcrowdButtonKind.Secondary,
                fullWidth = false
            )
        }
    }
}

/** "Alle Crowds (41)"; without a count from an older server just "Alle Crowds". */
fun allTitle(total: Int?): String = if (total == null) "Alle Crowds" else "Alle Crowds ($total)"

/** A highlight section as cards; left out when empty. */
private fun LazyListScope.cards(key: String, title: String, crowds: List<CrowdSummary>) {
    if (crowds.isEmpty()) return
    block("$key.title") { SectionTitle(title) }
    crowds.forEach { crowd -> block("$key.${crowd.id}") { CrowdSummaryCard(crowd) } }
}

/** A crowd in a long list: its mark, name and members – compact, so pages of 20 stay easy to scan. */
@Composable
fun CrowdRow(crowd: CrowdSummary) {
    val navigator = LocalNavigator.current
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(MildcrowdRadius.M.dp))
            .background(MildcrowdColors.Paper)
            .pressable({ navigator.open(NetworkRoute.Crowd(crowd.slug)) })
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("crowd.row.${crowd.slug}"),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CrowdMark(crowd)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(crowd.name, style = MildcrowdType.BodyBold, color = MildcrowdColors.Night, maxLines = 1)
            crowdDetail(crowd)?.let { Text(it, style = MildcrowdType.Caption, color = MildcrowdColors.Muted, maxLines = 1) }
        }
    }
}

/** "4 Mitglieder · du bist Gastgeber:in", or null when there is nothing to say. */
internal fun crowdDetail(crowd: CrowdSummary): String? {
    val parts = listOfNotNull(crowd.membersCount?.let(::membersLabel), "du bist Gastgeber:in".takeIf { crowd.role == "host" })
    return parts.joinToString(" · ").ifEmpty { null }
}

/** A crowd card of the overview: banner strip or colour surface, name, description and members. */
@Composable
fun CrowdSummaryCard(crowd: CrowdSummary) {
    val navigator = LocalNavigator.current
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(MildcrowdRadius.M.dp))
            .background(MildcrowdColors.Paper)
            .pressable({ navigator.open(NetworkRoute.Crowd(crowd.slug)) })
            .testTag("crowd.card.${crowd.slug}")
    ) {
        CrowdBanner(crowd, height = 80.dp)
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(crowd.name, style = MildcrowdType.CardTitle, color = MildcrowdColors.Night)
            Text(crowd.description, style = MildcrowdType.Small, color = MildcrowdColors.Ink2, maxLines = 3)
            crowdDetail(crowd)?.let { Text(it, style = MildcrowdType.Caption, color = MildcrowdColors.Muted) }
        }
    }
}

/** The banner of a crowd, or its colour surface with the web's soft circle. */
@Composable
fun CrowdBanner(crowd: CrowdSummary, modifier: Modifier = Modifier, height: Dp = 128.dp) {
    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .clipToBounds()
            .background(AvatarTint.surface(crowd.color))
            .clearAndSetSemantics {},
        contentAlignment = Alignment.BottomEnd
    ) {
        val banner = crowd.bannerUrl
        if (banner != null) {
            AuthorizedImage(
                banner,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().height(height)
            )
        } else {
            Box(
                Modifier
                    .offset(x = height * 0.3f, y = height * 0.5f)
                    .requiredSize(height * 1.4f)
                    .background(softCircle(crowd.color), CircleShape)
            )
        }
    }
}

/** The soft circle on a crowd colour; on the night surface a fixed line colour instead of see-through white. */
internal fun softCircle(color: String): Color = if (color == "night") {
    MildcrowdColors.NightLine
} else {
    MildcrowdColors.Paper.copy(alpha = 0.25f)
}
