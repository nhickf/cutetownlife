package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.PixelButton
import com.creativegrpcx.cutetownlife.core.designsystem.PixelPanel
import com.creativegrpcx.cutetownlife.core.designsystem.PixelParagraph
import com.creativegrpcx.cutetownlife.core.designsystem.PixelProgressBar
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing
import com.creativegrpcx.cutetownlife.core.ui.FRANCHISE_BUTTON
import com.creativegrpcx.cutetownlife.core.ui.ROUTE_FRANCHISE_BUTTON

/** The cards' width in art px. */
private const val TRANSPORT_WIDTH = 190

/** The chief desk's **Tricycle franchise** button (CTL-1009), until the franchise is held. */
@Composable
internal fun FranchiseButton(onAction: (WorldAction) -> Unit, modifier: Modifier = Modifier) {
    PixelButton(FRANCHISE_BUTTON, { onAction(WorldAction.OpenFranchise) }, modifier.testTag(FRANCHISE_BUTTON_TAG))
}

/** The franchise card (CTL-1009): the price lines, why it can't be bought now, **Not now** and **Get it · ₱1,500**. */
@Composable
internal fun FranchiseCardPanel(ui: FranchiseCardUi, onAction: (WorldAction) -> Unit, modifier: Modifier = Modifier) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    PixelPanel(
        modifier.widthIn(max = scale.dp(TRANSPORT_WIDTH)).fillMaxWidth().testTag(FRANCHISE_CARD_TAG),
        padding = Spacing.Space3,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
            PixelText(ui.title, style = CuteTown.type.title)
            ui.lines.forEach { PixelParagraph(it, color = colors.textSecondary) }
            ui.blocked?.let { PixelText(it, Modifier.testTag(FRANCHISE_BLOCKED_TAG), color = colors.statusDanger) }
            Row(
                Modifier.padding(top = scale.dp(Spacing.Space1)),
                horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2)),
            ) {
                PixelButton(
                    ui.notNow,
                    { onAction(if (ui.route) WorldAction.CloseRouteFranchise else WorldAction.CloseFranchise) },
                    Modifier.weight(1f),
                )
                PixelButton(
                    ui.buyButton,
                    { onAction(if (ui.route) WorldAction.BuyRouteFranchise else WorldAction.BuyFranchise) },
                    Modifier.weight(2f).testTag(FRANCHISE_BUY_TAG),
                    enabled = ui.blocked == null,
                )
            }
        }
    }
}

/**
 * The passenger card (CTL-1009): who rides where and the fare, **Pass** / **Take her**; once taken the drive card: "To
 * the market · 3 min", a bar and **Drive**. Drive fills the bar over [DRIVE_BAR_MS] (Compose state), then sends
 * [WorldAction.DriveRide].
 */
@Composable
internal fun PassengerCardPanel(ui: PassengerCardUi, onAction: (WorldAction) -> Unit, modifier: Modifier = Modifier) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    PixelPanel(
        modifier.widthIn(max = scale.dp(TRANSPORT_WIDTH)).fillMaxWidth().testTag(PASSENGER_CARD_TAG),
        padding = Spacing.Space3,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
            val drive = ui.drive
            if (drive == null) {
                PixelText(ui.title, style = CuteTown.type.title)
                ui.lines.forEach { PixelParagraph(it, color = colors.textSecondary) }
                Row(
                    Modifier.padding(top = scale.dp(Spacing.Space1)),
                    horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2)),
                ) {
                    PixelButton(
                        ui.passButton,
                        { onAction(WorldAction.PassPassenger(ui.passengerId)) },
                        Modifier.weight(1f).testTag(PASSENGER_PASS_TAG),
                    )
                    PixelButton(
                        ui.takeButton,
                        { onAction(WorldAction.TakePassenger(ui.passengerId)) },
                        Modifier.weight(1f).testTag(PASSENGER_TAKE_TAG),
                    )
                }
            } else {
                PixelText(drive.title, style = CuteTown.type.title)
                var driving by remember(ui.passengerId) { mutableStateOf(false) }
                val bar = remember(ui.passengerId) { Animatable(0f) }
                LaunchedEffect(driving) {
                    if (!driving) return@LaunchedEffect
                    bar.animateTo(1f, tween(DRIVE_BAR_MS, easing = LinearEasing))
                    onAction(WorldAction.DriveRide(ui.passengerId))
                }
                PixelProgressBar(bar.value, drive.title, widthArtPx = TRANSPORT_WIDTH - 2 * Spacing.Space3)
                PixelButton(
                    drive.button,
                    { driving = true },
                    Modifier.fillMaxWidth().padding(top = scale.dp(Spacing.Space1)).testTag(DRIVE_BUTTON_TAG),
                    enabled = !driving,
                )
            }
        }
    }
}

/** The chief desk's **Route franchise** button (CTL-1015): from Town, with a jeepney, until held. */
@Composable
internal fun RouteFranchiseButton(onAction: (WorldAction) -> Unit, modifier: Modifier = Modifier) {
    PixelButton(
        ROUTE_FRANCHISE_BUTTON,
        { onAction(WorldAction.OpenRouteFranchise) },
        modifier.testTag(ROUTE_FRANCHISE_BUTTON_TAG),
    )
}

/**
 * The jeepney's trip card (CTL-1015): "Village → City → Village · 2 h · 14 riders out" and a bar that fills over
 * [DRIVE_BAR_MS] (Compose state) as soon as it shows, then [WorldAction.DriveJeepneyTrip] goes out.
 */
@Composable
internal fun JeepneyTripCardPanel(
    ui: JeepneyTripCardUi,
    onAction: (WorldAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scale = CuteTown.scale
    PixelPanel(
        modifier.widthIn(max = scale.dp(TRANSPORT_WIDTH)).fillMaxWidth().testTag(JEEPNEY_TRIP_CARD_TAG),
        padding = Spacing.Space3,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
            PixelText(ui.title, style = CuteTown.type.title)
            val bar = remember(ui.hour) { Animatable(0f) }
            LaunchedEffect(ui.hour) {
                bar.animateTo(1f, tween(DRIVE_BAR_MS, easing = LinearEasing))
                onAction(WorldAction.DriveJeepneyTrip(ui.hour))
            }
            PixelProgressBar(bar.value, ui.title, widthArtPx = TRANSPORT_WIDTH - 2 * Spacing.Space3)
        }
    }
}
