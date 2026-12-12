package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Notice
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.StormStrength
import com.creativegrpcx.cutetownlife.core.sim.VehicleKind
import com.creativegrpcx.cutetownlife.core.sim.askForMechanicRefusal
import com.creativegrpcx.cutetownlife.core.sim.hasOtherMechanic
import com.creativegrpcx.cutetownlife.core.sim.mechanicAsked
import com.creativegrpcx.cutetownlife.core.sim.mechanicPrice
import com.creativegrpcx.cutetownlife.core.sim.mechanicRefusal
import com.creativegrpcx.cutetownlife.core.sim.playerMechanicPay
import com.creativegrpcx.cutetownlife.core.ui.ASKED_PLAYER_BUTTON
import com.creativegrpcx.cutetownlife.core.ui.BROKE_DOWN_CHOICE
import com.creativegrpcx.cutetownlife.core.ui.BROKE_DOWN_TITLE
import com.creativegrpcx.cutetownlife.core.ui.WALK_IT_HOME
import com.creativegrpcx.cutetownlife.core.ui.askPlayerButton
import com.creativegrpcx.cutetownlife.core.ui.brokeDownMorningLine
import com.creativegrpcx.cutetownlife.core.ui.mechanicButton
import com.creativegrpcx.cutetownlife.core.ui.vehicleStormNotice
import com.creativegrpcx.cutetownlife.core.ui.waitForMechanicButton

/*
 * Breakdowns and storm warnings on screen (CTL-1007, D-1502): the morning card's first line after a vehicle broke down
 * overnight, the card that follows the cards (Walk it home / Call a mechanic), and the typhoon eve's words by the
 * vehicle the player owns. The rules are core:sim's (Vehicles.kt, CTL-1005).
 */

/** The morning card with the vehicles that broke down overnight ([broke]) first (CTL-1007): one line each. */
internal fun MorningCard.withBreakdowns(player: Player, broke: List<VehicleKind>): MorningCard {
    val lines = broke.mapNotNull { kind ->
        player.vehicles[kind]?.let { brokeDownMorningLine(kind, it.condition) }
    }
    if (lines.isEmpty()) return this
    return copy(today = (lines + today).take(MORNING_LINES))
}

/**
 * The card after a breakdown (CTL-1007): [lines] (the morning line, then the choice), **Walk it home** ([walkButton])
 * and **Call a mechanic · ₱370** ([mechanic]), Disabled with [blocked] (the engine's refusal in words) under it. Before
 * the mechanic's hours (a morning wake-up, while the card holds walking) the button waits [waitMinutes] first: "Wait
 * 60 min, then call · ₱370", judged as at the opening.
 */
data class BreakdownCardUi(
    val kind: VehicleKind,
    val title: String,
    val lines: List<String>,
    val walkButton: String,
    val mechanic: String,
    val blocked: String?,
    val waitMinutes: Int = 0,
    /**
     * CTL-1021: on a server with another Trades-certified human, **Ask a player · ₱250**; once asked it reads "Asked ·
     * a player will come" ([asked], Disabled). [askBlocked] is the engine's refusal in words (the button is Disabled).
     * Null [askPlayer]: no button (offline, or nobody could come).
     */
    val askPlayer: String? = null,
    val asked: Boolean = false,
    val askBlocked: String? = null,
)

/**
 * The card for the first of [kinds] (the night's breakdowns, in order) still broken, or null: a repair (the Hardware
 * Store's or a mechanic's) makes it go.
 */
internal fun GameState.breakdownCard(
    player: Player,
    kinds: List<VehicleKind>,
    onServer: Boolean = false,
): BreakdownCardUi? {
    val kind = kinds.firstOrNull { player.vehicles[it]?.broken == true } ?: return null
    val vehicle = player.vehicles.getValue(kind)
    val opens = tunables.government.town.vehicles.mechanicOpens
    val wait = if (player.clock < opens) opens.minutes - player.clock.minutes else 0
    // Too early: judged as at the opening, after the wait the button sends first.
    val judged = if (wait > 0) {
        copy(players = players.map { if (it.id == player.id) it.copy(clock = opens) else it })
    } else {
        this
    }
    val refusal = judged.mechanicRefusal(player.id, kind)
    val price = mechanicPrice(kind)
    // CTL-1021: another player may fix it at the jeep stop, on a server with a certified human.
    val asked = mechanicAsked(player.id, kind) != null
    val showAsk = onServer && (asked || hasOtherMechanic(player.id))
    val askRefusal = if (showAsk && !asked) askForMechanicRefusal(player.id, kind) else null
    return BreakdownCardUi(
        kind = kind,
        title = BROKE_DOWN_TITLE,
        lines = listOf(brokeDownMorningLine(kind, vehicle.condition), BROKE_DOWN_CHOICE),
        walkButton = WALK_IT_HOME,
        mechanic = if (wait > 0) waitForMechanicButton(wait, price) else mechanicButton(price),
        blocked = refusal?.message(),
        waitMinutes = wait,
        askPlayer = if (!showAsk) {
            null
        } else if (asked) {
            ASKED_PLAYER_BUTTON
        } else {
            askPlayerButton(playerMechanicPay(kind))
        },
        asked = asked,
        askBlocked = askRefusal?.message(),
    )
}

/**
 * [notice]'s words on [this] player's phone (CTL-1007): the typhoon eve's line names the vehicle when the player owns
 * exactly one that isn't leased, else "your vehicles".
 */
internal fun Player.stormNoticeText(notice: Notice): String {
    val kind = vehicles.values.filter { !it.leased }.singleOrNull()?.kind
    return vehicleStormNotice(
        StormStrength.entries.firstOrNull { it.name == notice.args.getOrNull(0) },
        notice.args.getOrNull(1) == "true",
        kind,
    )
}

/** Test tags of the breakdown card's parts. */
const val BREAKDOWN_CARD_TAG = "breakdown-card"
const val BREAKDOWN_WALK_TAG = "breakdown-walk"
const val BREAKDOWN_MECHANIC_TAG = "breakdown-mechanic"
const val BREAKDOWN_BLOCKED_TAG = "breakdown-blocked"
const val BREAKDOWN_ASK_TAG = "breakdown-ask"

private const val BREAKDOWN_WIDTH = 180

/** The breakdown card (CTL-1007): the lines, why the mechanic can't come when he can't, and the two buttons. */
@Composable
internal fun BreakdownCardPanel(card: BreakdownCardUi, onAction: (WorldAction) -> Unit, modifier: Modifier = Modifier) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    PixelPanel(
        modifier.widthIn(max = scale.dp(BREAKDOWN_WIDTH)).fillMaxWidth().testTag(BREAKDOWN_CARD_TAG),
        padding = Spacing.Space3,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
            PixelText(card.title, style = CuteTown.type.title, color = colors.statusDanger)
            card.lines.forEach { PixelText(it, color = colors.textSecondary) }
            card.blocked?.let { PixelText(it, Modifier.testTag(BREAKDOWN_BLOCKED_TAG), color = colors.statusDanger) }
            Column(
                Modifier.padding(top = scale.dp(Spacing.Space1)),
                verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
            ) {
                PixelButton(
                    card.walkButton,
                    { onAction(WorldAction.WalkItHome) },
                    Modifier.fillMaxWidth().testTag(BREAKDOWN_WALK_TAG),
                )
                PixelButton(
                    card.mechanic,
                    {
                        onAction(
                            if (card.waitMinutes > 0) {
                                WorldAction.WaitForMechanic(card.kind, card.waitMinutes)
                            } else {
                                WorldAction.CallMechanic(card.kind)
                            },
                        )
                    },
                    Modifier.fillMaxWidth().testTag(BREAKDOWN_MECHANIC_TAG),
                    enabled = card.blocked == null,
                )
                card.askPlayer?.let { label ->
                    PixelButton(
                        label,
                        { onAction(WorldAction.AskForMechanic(card.kind)) },
                        Modifier.fillMaxWidth().testTag(BREAKDOWN_ASK_TAG),
                        enabled = !card.asked && card.askBlocked == null,
                    )
                }
            }
        }
    }
}
