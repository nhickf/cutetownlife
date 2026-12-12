package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.PixelButton
import com.creativegrpcx.cutetownlife.core.designsystem.PixelPanel
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.Primitives
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing
import com.creativegrpcx.cutetownlife.core.sim.WakeChoice
import com.creativegrpcx.cutetownlife.core.ui.TRANSPORT_SECTION

/**
 * The night summary (D-105): the stall, the rest of today's money and its total, goods back to the bag or spoiled,
 * XP and regulars, storm warnings (D-206), cash now, tomorrow and the wake line, then **Sleep**. It scrolls when the
 * day had a lot in it.
 */
@Composable
internal fun NightSummaryPanel(sheet: NightSheet, onSleep: () -> Unit, modifier: Modifier = Modifier) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    PixelPanel(modifier.widthIn(max = scale.dp(SUMMARY_WIDTH)).testTag(NIGHT_TAG), padding = Spacing.Space3) {
        // The lines scroll; Sleep stays under them, in view on a landscape phone too (CTL-872).
        Column(Modifier.heightIn(max = scale.dp(SUMMARY_HEIGHT))) {
            Column(
                Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
            ) {
                PixelText(sheet.title, style = CuteTown.type.title)
                sheet.heading?.let { PixelText(it, color = colors.textSecondary) }
                Section("Stall", sheet.stall)
                Section("Today", sheet.today + sheet.total)
                Section(TRANSPORT_SECTION, sheet.transport + listOfNotNull(sheet.transportNet))
                Section("Goods", sheet.goods)
                Section("Growth", sheet.growth)
                Section("Animals", sheet.livestock)
                Section("Village", sheet.village)
                Section("Between players", sheet.between)
                if (sheet.storms.isNotEmpty()) {
                    PixelText("Storm warning", color = colors.statusDanger)
                    sheet.storms.forEach { PixelText(it, color = colors.statusDanger) }
                    sheet.stormAdvice?.let { PixelText(it, color = colors.textSecondary) }
                }
                Line(sheet.cashNow)
                sheet.owed?.let { Line(it) }
                PixelText("Tomorrow: ${sheet.tomorrow}", color = colors.textSecondary)
                PixelText(sheet.wake, color = colors.textSecondary)
            }
            PixelButton("Sleep", onSleep, Modifier.fillMaxWidth().padding(top = scale.dp(Spacing.Space2)))
        }
    }
}

@Composable
private fun Section(title: String, lines: List<SummaryLine>) {
    if (lines.isEmpty()) return
    PixelText(title, color = CuteTown.colors.textSecondary)
    lines.forEach { Line(it) }
}

/** D-105's `Summary line`: the label left, the amount right, coloured by kind (the sign says it too). */
@Composable
private fun Line(line: SummaryLine) {
    val colors = CuteTown.colors
    val color = when (line.kind) {
        LineKind.Plain, LineKind.Total -> colors.textPrimary
        LineKind.Income -> colors.statusPositive
        LineKind.Cost, LineKind.Danger -> colors.statusDanger
    }
    val style = if (line.kind == LineKind.Total) CuteTown.type.title else CuteTown.type.text
    // CTL-1036: a gap between a long label and its amount ("Eggplant · Fair · 18 of 25" touched its "+₱1,504").
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(CuteTown.scale.dp(Spacing.Space2)),
    ) {
        PixelText(
            line.label,
            Modifier.weight(1f),
            style = style,
            color = if (line.amount ==
                null
            ) {
                color
            } else {
                colors.textPrimary
            },
        )
        line.amountText?.let { PixelText(it, style = style, color = color) }
    }
}

/**
 * The pass-out screen (D-206): a dark screen, who brought you home, and the two choices. The healer comes first
 * when cash covers the fee (else what cash can't cover becomes debt, and Rest comes first).
 */
@Composable
internal fun PassOutScreen(wake: WakeUi, onChoose: (WakeChoice) -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    Box(Modifier.fillMaxSize().background(PASS_OUT_SCRIM).testTag(PASS_OUT_TAG), contentAlignment = Alignment.Center) {
        PixelPanel(Modifier.widthIn(max = scale.dp(SUMMARY_WIDTH)), padding = Spacing.Space3) {
            Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2))) {
                PixelText("You passed out", style = CuteTown.type.title)
                PixelText("A neighbour found you and carried you home.", color = colors.textSecondary)
                val healer: @Composable () -> Unit = {
                    PixelButton(
                        "Pay the healer ${wake.healerFee}",
                        { onChoose(WakeChoice.HEALER) },
                        Modifier.fillMaxWidth(),
                    )
                    PixelText(
                        "Wake with ${wake.healerStamina} stamina." +
                            if (wake.canAfford) "" else " Cash won't cover it: the rest becomes debt.",
                        color = if (wake.canAfford) colors.textSecondary else colors.statusWarning,
                    )
                }
                val rest: @Composable () -> Unit = {
                    PixelButton("Rest", { onChoose(WakeChoice.REST) }, Modifier.fillMaxWidth())
                    PixelText(
                        "Free. Wake with ${wake.restStamina} stamina.",
                        color = colors.textSecondary,
                    )
                }
                if (wake.canAfford) {
                    healer()
                    rest()
                } else {
                    rest()
                    healer()
                }
            }
        }
    }
}

/**
 * The morning card (D-604): the date and weekday (or the season's name on its first day), today's weather, then at
 * most three lines. A tap or the first step puts it away; the HUD and controls stay usable behind it.
 */
@Composable
internal fun MorningCardPanel(card: MorningCard, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    PixelPanel(
        modifier.widthIn(max = scale.dp(MORNING_WIDTH)).testTag(MORNING_TAG).clickable(onClick = onDismiss),
        padding = Spacing.Space3,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
            PixelText(card.title, style = CuteTown.type.title)
            card.season?.let { PixelText(it.subtitle, color = colors.textSecondary) }
            PixelText(card.weatherLine, color = colors.statusInfo)
            if (card.today.isNotEmpty()) {
                PixelText("Today", color = colors.textSecondary)
                card.today.forEach { PixelText(it) }
            }
            card.season?.let { season ->
                PixelText("Last season", color = colors.textSecondary)
                season.lastSeason.forEach { PixelText(it) }
                PixelText("This season", color = colors.textSecondary)
                PixelText(season.thisSeason)
                season.notes.forEach { PixelText(it, color = colors.textSecondary) }
            }
        }
    }
}

/** The night summary's, the pass-out screen's and the morning card's nodes (UI tests). */
const val NIGHT_TAG = "night-summary"
const val PASS_OUT_TAG = "pass-out"
const val MORNING_TAG = "morning-card"

/** Panel sizes, art px: the summary and pass-out panel, and the morning card (D-604: 200 px wide). */
private const val SUMMARY_WIDTH = 220
private const val SUMMARY_HEIGHT = 240
private const val MORNING_WIDTH = 200

/** The pass-out screen's darkness over the world. */
private val PASS_OUT_SCRIM: Color = Primitives.Wood900.copy(alpha = 0.85f)
