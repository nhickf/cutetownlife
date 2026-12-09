package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.PixelButton
import com.creativegrpcx.cutetownlife.core.designsystem.PixelPanel
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.DramaTunables
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Sickness
import com.creativegrpcx.cutetownlife.core.sim.Theft
import com.creativegrpcx.cutetownlife.core.sim.healerFee
import com.creativegrpcx.cutetownlife.core.sim.netWorth
import com.creativegrpcx.cutetownlife.core.ui.THEFT_PREVENTION
import com.creativegrpcx.cutetownlife.core.ui.dayLabel
import com.creativegrpcx.cutetownlife.core.ui.seeHealerButton
import com.creativegrpcx.cutetownlife.core.ui.sickMorningLine
import com.creativegrpcx.cutetownlife.core.ui.theftMorningLine

/*
 * Incidents on screen (CTL-960, D-1404): the night's theft and cold on the morning card, the HUD's Sick chip, and
 * the small card that opens from it with the healer's cure. The engine's numbers (healerFee, sickTreatMinutes)
 * are read, never copied.
 */

/**
 * The morning card with the night's incidents first (CTL-960): a [theft]'s line and what keeps thieves away, then a
 * cold's line ([sick]), within the card's lines.
 */
internal fun MorningCard.withIncidents(theft: Theft?, sick: Sickness?, drama: DramaTunables): MorningCard {
    val lines = buildList {
        theft?.let {
            add(theftMorningLine(it))
            add(THEFT_PREVENTION)
        }
        sick?.let { add(sickMorningLine(it.until, drama)) }
    }
    if (lines.isEmpty()) return this
    return copy(today = (lines + today).take(MORNING_LINES))
}

/** The Sick chip's words after "Sick · until": "06:00 Rainy 12", the morning after the cold's last day. */
internal fun sickUntilLabel(sick: Sickness): String = "${Clock.at(6, 0)} ${GameDate(sick.until + 1).dayLabel}"

/** The Cancel line of the sick card. */
internal const val SICK_NOT_NOW = "Not now"

/**
 * The small card the Sick chip opens (CTL-960): the cold's [lines], **See the healer · ₱N** as [button] with
 * [blocked] (the engine's refusal in words, "Not enough cash" or "Too late") when it can't be had, and **Not now**.
 */
data class SickCardUi(
    val lines: List<String>,
    val button: String,
    val blocked: String?,
    val dismiss: String = SICK_NOT_NOW,
)

/** The sick card for [player], or null when they aren't sick. */
internal fun GameState.sickCard(player: Player): SickCardUi? {
    val sick = player.sick ?: return null
    val fee = tunables.healerFee(netWorth(player.id))
    return SickCardUi(
        lines = listOf(sickMorningLine(sick.until, tunables.drama)),
        button = seeHealerButton(fee),
        blocked = treatBlocked(player, fee),
    )
}

/** Why the healer can't be seen now, from the engine's refusals computed before sending; null when they can. */
internal fun GameState.treatBlocked(player: Player, fee: Long = tunables.healerFee(netWorth(player.id))): String? =
    when {
        player.cash < fee -> "Not enough cash"
        player.clock.minutes + tunables.drama.sickTreatMinutes > Clock.DAY_LENGTH -> "Too late"
        else -> null
    }

/** Test tags of the sick card's parts. */
const val SICK_CARD_TAG = "sick-card"
const val SICK_HEAL_TAG = "sick-heal"
const val SICK_NOT_NOW_TAG = "sick-not-now"
const val SICK_BLOCKED_TAG = "sick-blocked"

private const val SICK_WIDTH = 180

/** The sick card (CTL-960): its lines, why the cure isn't there when it isn't, **See the healer** and **Not now**. */
@Composable
internal fun SickCardPanel(card: SickCardUi, onAction: (WorldAction) -> Unit, modifier: Modifier = Modifier) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    PixelPanel(
        modifier.widthIn(max = scale.dp(SICK_WIDTH)).fillMaxWidth().testTag(SICK_CARD_TAG),
        padding = Spacing.Space3,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
            PixelText("Under the weather", style = CuteTown.type.title)
            card.lines.forEach { PixelText(it, color = colors.textSecondary) }
            card.blocked?.let { PixelText(it, Modifier.testTag(SICK_BLOCKED_TAG), color = colors.statusDanger) }
            Row(
                Modifier.padding(top = scale.dp(Spacing.Space1)),
                horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2)),
            ) {
                PixelButton(
                    card.dismiss,
                    { onAction(WorldAction.CloseSickCard) },
                    Modifier.weight(1f).testTag(SICK_NOT_NOW_TAG),
                )
                PixelButton(
                    card.button,
                    { onAction(WorldAction.TreatSickness) },
                    Modifier.weight(2f).testTag(SICK_HEAL_TAG),
                    enabled = card.blocked == null,
                )
            }
        }
    }
}
