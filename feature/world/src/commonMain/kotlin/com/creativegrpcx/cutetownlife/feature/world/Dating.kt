package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.Villagers as Roster
import com.creativegrpcx.cutetownlife.core.sim.DatePlace
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.ROMANCE_POST_UNTIL
import com.creativegrpcx.cutetownlife.core.sim.dateBetter
import com.creativegrpcx.cutetownlife.core.sim.dateEnds
import com.creativegrpcx.cutetownlife.core.sim.dateStarts
import com.creativegrpcx.cutetownlife.core.sim.dinnerPrice
import com.creativegrpcx.cutetownlife.core.sim.eateryOpen
import com.creativegrpcx.cutetownlife.core.sim.freeForDate
import com.creativegrpcx.cutetownlife.core.sim.friendshipWith
import com.creativegrpcx.cutetownlife.core.sim.isJewelry
import com.creativegrpcx.cutetownlife.core.sim.isRomanceCandidate
import com.creativegrpcx.cutetownlife.core.ui.dateScene
import com.creativegrpcx.cutetownlife.core.ui.pesos
import com.creativegrpcx.cutetownlife.core.ui.title

/** The ask-out card (CTL-900, D-1302): [title] "Ask Ivy out?", the [body], **Ask her out** / **Not now**. */
data class AskOutUi(
    val villagerId: String,
    val title: String,
    val body: String,
    val confirm: String,
    val dismiss: String = ASK_OUT_DISMISS,
)

internal const val ASK_OUT_DISMISS = "Not now"

/**
 * Whether giving [itemId] to [villagerId] asks them out and so asks the player first (CTL-900): jewelry, a romance
 * candidate who isn't [player]'s partner already, at [askOutHearts][com.creativegrpcx.cutetownlife.core.sim.RelationshipTunables.askOutHearts]
 * hearts or more. Below that, or for anyone else, the gift just goes.
 */
internal fun GameState.asksOut(player: Player, villagerId: String, itemId: String): Boolean = isJewelry(itemId) &&
    isRomanceCandidate(villagerId) &&
    player.partner?.villagerId != villagerId &&
    player.friendshipWith(villagerId).hearts(tunables) >= tunables.relationships.askOutHearts

/** The ask card for [villagerId]: "Ask Ivy out?", "Jewelry given at 8 hearts asks Ivy to date you. She dates ...". */
internal fun GameState.askOutUi(villagerId: String): AskOutUi? {
    val villager = Roster.byId(villagerId) ?: return null
    val pronoun = villager.pronoun
    return AskOutUi(
        villagerId = villagerId,
        title = "Ask ${villager.name} out?",
        body = "Jewelry given at ${tunables.relationships.askOutHearts} hearts asks ${villager.name} to date you. " +
            "${pronoun.subject.cap()} dates one person at a time.",
        confirm = "Ask ${pronoun.objective} out",
    )
}

/** The toast when a yes lands. */
internal fun datingToast(name: String): String = "You and $name are dating"

/** The toast after a date. */
internal fun dateToast(name: String): String = "Date with $name: hearts up"

private fun String.cap(): String = replaceFirstChar { it.uppercase() }

/** One place on the date sheet: "Riverside at sunset · free", "Dinner at the eatery · ₱190". */
data class DatePlaceRow(val place: DatePlace, val label: String, val selected: Boolean)

/**
 * The date sheet (CTL-900, D-1302): "A date with Ivy", a [rows] entry per place, the [meet] line ("Meet at 18:00",
 * null when the date starts now), the [button] ("Ask · Riverside at sunset") that is Disabled when [blocked] says why,
 * the [meeting] clock (when the date starts) and [waitMinutes] to wait for it first.
 */
data class DateSheetUi(
    val villagerId: String,
    val name: String,
    val title: String,
    val rows: List<DatePlaceRow>,
    val selected: DatePlace,
    val meet: String?,
    val button: String,
    val blocked: String?,
    val meeting: Clock,
    val waitMinutes: Int,
)

/** The first minute a date can start for [player] with [villagerId]: not before the evening, nor while they work. */
internal fun GameState.dateMeeting(player: Player, villagerId: String): Clock {
    val t = tunables.relationships
    val start = maxOf(player.clock, t.dateStarts)
    return if (freeForDate(villagerId, start)) start else ROMANCE_POST_UNTIL.getValue(villagerId)
}

/** [place]'s price today: dinner's, else none. */
private fun GameState.datePrice(place: DatePlace): Long = if (place == DatePlace.EATERY_DINNER) dinnerPrice() else 0L

/** The date sheet for [player]'s partner [villagerId] with [selected] chosen; null when they aren't the partner. */
internal fun GameState.dateSheet(player: Player, villagerId: String, selected: DatePlace): DateSheetUi? {
    val partner = player.partner?.takeIf { it.villagerId == villagerId } ?: return null
    val villager = Roster.byId(villagerId) ?: return null
    val t = tunables.relationships
    val meeting = dateMeeting(player, villagerId)
    val price = datePrice(selected)
    val postEnd = ROMANCE_POST_UNTIL[villagerId]
    val blocked = when {
        partner.lastDate == date -> "Date today"

        postEnd != null && postEnd >= t.dateEnds && !freeForDate(villagerId, player.clock) ->
            "${villager.pronoun.subject.cap()}'s working until $postEnd"

        meeting >= t.dateEnds -> "Too late"

        selected == DatePlace.EATERY_DINNER && !tunables.eateryOpen(meeting) -> "Eatery closed"

        player.cash < price -> "Not enough cash"

        else -> null
    }
    val wait = meeting.minutes - player.clock.minutes
    return DateSheetUi(
        villagerId = villagerId,
        name = villager.name,
        title = "A date with ${villager.name}",
        rows = DatePlace.entries.map {
            val cost = datePrice(it)
            DatePlaceRow(it, "${it.title()} · ${if (cost == 0L) "free" else pesos(cost)}", it == selected)
        },
        selected = selected,
        meet = "Meet at $meeting".takeIf { wait > 0 },
        button = "Ask · ${selected.title()}",
        blocked = blocked,
        meeting = meeting,
        waitMinutes = wait.coerceAtLeast(0),
    )
}

/** The date's scene as a [HeartSceneUi] (CTL-900), null when the sheet is blocked or the words don't exist. */
internal fun GameState.dateSceneUi(player: Player, villagerId: String, place: DatePlace, serial: Int): HeartSceneUi? {
    val sheet = dateSheet(player, villagerId, place)?.takeIf { it.blocked == null } ?: return null
    val scene = dateScene(villagerId, place, dateBetter(player.id, villagerId, place)) ?: return null
    val villager = Roster.byId(villagerId) ?: return null
    return HeartSceneUi(
        villagerId = villagerId,
        name = villager.name,
        look = villager.id,
        playerName = player.name,
        threshold = 0,
        scene = scene,
        tint = if (place == DatePlace.RIVERSIDE_SUNSET) SceneTint.Sunset else sceneTint(sheet.meeting),
        serial = serial,
        date = place,
        waitMinutes = sheet.waitMinutes,
    )
}
