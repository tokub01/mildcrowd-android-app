package de.velwebsolutions.mildcrowd.membership.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.velwebsolutions.mildcrowd.design.components.AsyncMildcrowdButton
import de.velwebsolutions.mildcrowd.design.components.Banner
import de.velwebsolutions.mildcrowd.design.components.BannerKind
import de.velwebsolutions.mildcrowd.design.components.LoadableView
import de.velwebsolutions.mildcrowd.design.components.MildcrowdButtonKind
import de.velwebsolutions.mildcrowd.design.components.MildcrowdScreen
import de.velwebsolutions.mildcrowd.design.components.PageHeader
import de.velwebsolutions.mildcrowd.design.navigation.LocalNavigator
import de.velwebsolutions.mildcrowd.design.theme.MildcrowdColors
import de.velwebsolutions.mildcrowd.design.theme.MildcrowdRadius
import de.velwebsolutions.mildcrowd.design.theme.MildcrowdType
import de.velwebsolutions.mildcrowd.membership.billing.PlayProduct
import de.velwebsolutions.mildcrowd.membership.billing.PlayProducts

/**
 * "Mitgliedschaft wählen" in the app (iOS `AppleCheckoutView`): the tiers as Google Play subscriptions, monthly or
 * yearly, with Play's price and the terms next to the button (renewal, cancellation, AGB, Datenschutz, "Käufe
 * wiederherstellen"). Prices, names and descriptions come from the Play Console. Before the purchase the screen also names
 * the 14-day right of withdrawal and that Google handles withdrawal and refunds (Art. 246a § 1 Abs. 2 EGBGB, AGB § 6 and
 * § 10), the Preisgarantie of the founding seats (AGB § 5) and links the Widerrufsbelehrung.
 */
@Composable
fun PlayCheckoutScreen(viewModel: PlayCheckoutViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val activity = LocalContext.current.findActivity()
    val navigator = LocalNavigator.current
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.resumed() }
    PlayCheckoutContent(
        state = state,
        onRetry = viewModel.retry(viewModel::load),
        onSelectRhythm = viewModel::selectRhythm,
        onPurchase = { product -> if (viewModel.purchase(activity, product)) backToOverview(navigator) },
        onRestore = viewModel::restore,
        onDismissMessage = viewModel::dismissMessage,
        onDismissError = viewModel::dismissError
    )
}

/** The checkout without its view model, for the app and for tests. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayCheckoutContent(
    state: CheckoutUiState,
    onRetry: suspend () -> Unit,
    onSelectRhythm: (String) -> Unit,
    onPurchase: suspend (PlayProduct) -> Unit,
    onRestore: suspend () -> Unit,
    onDismissMessage: () -> Unit = {},
    onDismissError: () -> Unit = {}
) {
    val openWebsite = rememberOpenWebsite(LocalNavigator.current)
    MildcrowdScreen(
        "Mitglied werden",
        message = state.message,
        error = state.error,
        onDismissMessage = onDismissMessage,
        onDismissError = onDismissError
    ) {
        MembershipPage {
            PageHeader(
                "Bleib in der Mildcrowd.",
                eyebrow = "Mitgliedschaft",
                lead = "Werbefrei und ohne Algorithmus, getragen von den Mitgliedern."
            )
            val rhythms = listOf(PlayProducts.MONTHLY to "Monatlich", PlayProducts.YEARLY to "Jährlich · 2 Monate geschenkt")
            // Both segments as high as the taller label, so "Jährlich · 2 Monate geschenkt" may wrap without a step.
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().height(IntrinsicSize.Min).testTag("checkout.rhythm")) {
                rhythms.forEachIndexed { index, (rhythm, label) ->
                    SegmentedButton(
                        selected = state.rhythm == rhythm,
                        onClick = { onSelectRhythm(rhythm) },
                        shape = SegmentedButtonDefaults.itemShape(index, rhythms.size),
                        modifier = Modifier.fillMaxHeight(),
                        colors = SegmentedButtonDefaults.colors(
                            activeContainerColor = MildcrowdColors.Night,
                            activeContentColor = MildcrowdColors.OnNight,
                            inactiveContainerColor = MildcrowdColors.Paper,
                            inactiveContentColor = MildcrowdColors.Night
                        )
                    ) { Text(label, style = MildcrowdType.SmallBold) }
                }
            }
            LoadableView(state.offers, onRetry = onRetry) { offers ->
                when {
                    state.alreadyMember != null -> Text(
                        state.alreadyMember.text(),
                        style = MildcrowdType.Body,
                        color = MildcrowdColors.Ink2,
                        modifier = Modifier.testTag("checkout.alreadyMember")
                    )

                    state.beforeLaunch -> Text(
                        "Mitglied werden kannst du ab dem Start von Mildcrowd.",
                        style = MildcrowdType.Body,
                        color = MildcrowdColors.Ink2,
                        modifier = Modifier.testTag("checkout.beforeLaunch")
                    )

                    offers.isEmpty() -> Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Text(
                            "Mitgliedschaften können in der App gerade nicht abgeschlossen werden. Bitte versuche es später noch einmal.",
                            style = MildcrowdType.Body,
                            color = MildcrowdColors.Ink2,
                            modifier = Modifier.testTag("checkout.unavailable")
                        )
                        AsyncMildcrowdButton(
                            "Noch einmal versuchen",
                            onRetry,
                            Modifier.testTag("checkout.retry"),
                            kind = MildcrowdButtonKind.Secondary,
                            fullWidth = false
                        )
                    }

                    else -> Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        if (!state.canPurchase) {
                            Banner(
                                PlayCheckoutViewModel.NOT_YET_AVAILABLE,
                                Modifier.testTag("checkout.notYetAvailable"),
                                kind = BannerKind.Info
                            )
                        }
                        offers.forEach { offer ->
                            offer.product(state.rhythm)?.let { product ->
                                OfferCard(offer.tier, product, enabled = state.canPurchase && state.purchasing == null, onPurchase)
                            }
                        }
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Alle Preise inkl. 19 % USt. Bezahlt wird über dein Google-Konto. Das Abo verlängert sich automatisch um die " +
                        "gewählte Laufzeit, wenn du es nicht vor Ablauf kündigst. Kündigen kannst du jederzeit " +
                        "in der Google Play Store App " +
                        "unter Profil → Zahlungen & Abos → Abos; die Stufe wechseln geht in der App derzeit nicht, schreib uns dazu. " +
                        "Hat Google ein Jahresabo automatisch verlängert, kannst du es danach jederzeit mit einem Monat Frist beenden: " +
                        "im Play Store kündigen und uns schreiben, den Rest erstatten wir dir (AGB § 6).",
                    style = MildcrowdType.Caption,
                    color = MildcrowdColors.Muted
                )
                // Art. 246a § 1 Abs. 2 EGBGB before the purchase, like checkout.blade.php: the right of withdrawal, and that
                // for a Google Play purchase it is exercised with Google, not with Mildcrowd (AGB § 6 and § 10).
                Text(
                    "Du kannst den Kauf 14 Tage lang widerrufen, am besten bei Google Play. Erklärst du den Widerruf uns gegenüber, " +
                        "gilt er trotzdem, und wir erstatten, was Google danach noch abbucht (AGB § 6 und § 10).",
                    style = MildcrowdType.Caption,
                    color = MildcrowdColors.Muted,
                    modifier = Modifier.testTag("checkout.withdrawal")
                )
                Text(
                    "Die ersten 1 000 Mitglieder bekommen eine Preisgarantie (AGB § 5).",
                    style = MildcrowdType.Caption,
                    color = MildcrowdColors.Muted
                )
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    InlineLink("AGB", { openWebsite("/agb") }, color = MildcrowdColors.Night)
                    InlineLink("Datenschutz", { openWebsite("/datenschutz") }, color = MildcrowdColors.Night)
                    InlineLink("Widerrufsbelehrung", { openWebsite("/widerrufsbelehrung") }, color = MildcrowdColors.Night)
                }
                AsyncMildcrowdButton(
                    "Käufe wiederherstellen",
                    onRestore,
                    Modifier.testTag("checkout.restore"),
                    kind = MildcrowdButtonKind.Secondary,
                    fullWidth = false
                )
            }
        }
    }
}

@Composable
private fun OfferCard(tier: String, product: PlayProduct, enabled: Boolean, onPurchase: suspend (PlayProduct) -> Unit) {
    val highlighted = tier == "mittendrin"
    val shape = RoundedCornerShape(MildcrowdRadius.M.dp)
    val price = "${product.price} ${product.period.per}".trim()
    Column(
        Modifier
            .fillMaxWidth()
            .background(MildcrowdColors.Paper, shape)
            .border(if (highlighted) 2.dp else 1.dp, if (highlighted) MildcrowdColors.Night else MildcrowdColors.PaperLine, shape)
            .padding(18.dp)
            .testTag("checkout.tier.$tier"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(product.name, style = MildcrowdType.heading(), color = MildcrowdColors.Night)
        if (product.description.isNotEmpty()) Text(product.description, style = MildcrowdType.Small, color = MildcrowdColors.Ink2)
        Text(price, style = MildcrowdType.BodyBold, color = MildcrowdColors.Night, modifier = Modifier.testTag("checkout.price.$tier"))
        AsyncMildcrowdButton(
            "Kostenpflichtig abonnieren",
            { onPurchase(product) },
            Modifier
                .testTag("checkout.subscribe.$tier")
                .semantics { contentDescription = "${product.name} für $price abonnieren" },
            kind = if (highlighted) MildcrowdButtonKind.Primary else MildcrowdButtonKind.Secondary,
            enabled = enabled
        )
    }
}

/** The activity Play's purchase sheet opens over. */
private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
