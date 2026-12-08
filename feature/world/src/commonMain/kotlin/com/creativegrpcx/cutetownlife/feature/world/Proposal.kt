package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.Villagers as Roster
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.RingTier
import com.creativegrpcx.cutetownlife.core.sim.friendshipWith
import com.creativegrpcx.cutetownlife.core.sim.isRing
import com.creativegrpcx.cutetownlife.core.ui.movedInLine
import com.creativegrpcx.cutetownlife.core.ui.proposalScene

/** The propose card (CTL-904, D-1303): [title] "Propose to Ivy?", the [body], **Propose** / **Not now**. */
data class ProposeUi(
    val villagerId: String,
    val title: String,
    val body: String,
    val confirm: String = PROPOSE_CONFIRM,
    val dismiss: String = ASK_OUT_DISMISS,
)

internal const val PROPOSE_CONFIRM = "Propose"

/**
 * Whether giving [itemId] to [villagerId] is a proposal and so asks the player first (CTL-904; the engine's
 * isProposing is internal): a ring to [player]'s partner, not yet engaged, at
 * [proposeHearts][com.creativegrpcx.cutetownlife.core.sim.RelationshipTunables.proposeHearts] hearts or more. Below
 * that, or for anyone else, a ring is a plain gift.
 */
internal fun GameState.proposes(player: Player, villagerId: String, itemId: String): Boolean = isRing(itemId) &&
    player.partner?.villagerId == villagerId &&
    player.engaged == null &&
    player.friendshipWith(villagerId).hearts(tunables) >= tunables.relationships.proposeHearts

/** The card for [villagerId]: "Propose to Ivy?", "At 10 hearts Ivy says yes. A finer ring makes a bigger wedding...". */
internal fun GameState.proposeUi(villagerId: String): ProposeUi? {
    val villager = Roster.byId(villagerId) ?: return null
    return ProposeUi(
        villagerId = villagerId,
        title = "Propose to ${villager.name}?",
        body = "At ${tunables.relationships.proposeHearts} hearts ${villager.name} says yes. " +
            "A finer ring makes a bigger wedding: more guests, more reputation.",
    )
}

/** The toast when the proposal is made. */
internal fun engagedToast(name: String): String = "You and $name are engaged"

/** The proposal's scene as a [HeartSceneUi] (CTL-904): core:ui's [proposalScene], null for a villager without words. */
internal fun GameState.proposalSceneUi(player: Player, villagerId: String, ring: RingTier, serial: Int): HeartSceneUi? {
    val scene = proposalScene(villagerId, ring) ?: return null
    val villager = Roster.byId(villagerId) ?: return null
    return HeartSceneUi(
        villagerId = villagerId,
        name = villager.name,
        look = villager.id,
        playerName = player.name,
        threshold = 0,
        scene = scene,
        tint = sceneTint(player.clock),
        serial = serial,
        proposal = ring,
    )
}

/** The break-up card (CTL-904): [title] "Break up with Ivy?", the [message], a danger **Break up**. */
data class BreakUpUi(
    val villagerId: String,
    val title: String,
    val message: String = BREAK_UP_MESSAGE,
    val confirm: String = BREAK_UP,
    val dismiss: String = ASK_OUT_DISMISS,
)

internal const val BREAK_UP = "Break up"
internal const val BREAK_UP_MESSAGE = "You stay friends. The ring is not returned."

/** The break-up card for [villagerId]. */
internal fun breakUpUi(villagerId: String): BreakUpUi? =
    Roster.byId(villagerId)?.let { BreakUpUi(villagerId, "Break up with ${it.name}?") }

/** The toast after a break-up. */
internal fun breakUpToast(name: String): String = "You and $name broke up"

/** True while [villagerId] is [player]'s dating or engaged partner (the profile's Break up shows). */
internal fun Player.canBreakUpWith(villagerId: String): Boolean =
    partner?.villagerId == villagerId || engaged?.villagerId == villagerId

/** The morning after the night the spouse moved in (CTL-904): [movedIn]'s line comes first, the lines at most [MORNING_LINES]. */
internal fun MorningCard.withMovedIn(movedIn: String?): MorningCard =
    if (movedIn == null) this else copy(today = (listOf(movedInLine(movedIn)) + today).take(MORNING_LINES))
