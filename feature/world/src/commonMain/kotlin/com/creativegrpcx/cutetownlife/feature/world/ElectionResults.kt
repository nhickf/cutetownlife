package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Villagers as Roster
import com.creativegrpcx.cutetownlife.core.sim.ElectionResult
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Holder
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.RaceResult
import com.creativegrpcx.cutetownlife.core.sim.Seat
import com.creativegrpcx.cutetownlife.core.sim.TownLevel
import com.creativegrpcx.cutetownlife.core.ui.HeartScene
import com.creativegrpcx.cutetownlife.core.ui.SceneBeat
import com.creativegrpcx.cutetownlife.core.ui.SceneLine
import com.creativegrpcx.cutetownlife.core.ui.SceneSpeaker
import com.creativegrpcx.cutetownlife.core.ui.chiefTitle
import com.creativegrpcx.cutetownlife.core.ui.dayLabel

// The election's results card and the oath (CTL-937, D-1401): after the night summary, before the landfall card.

/** The results card's two buttons. */
internal const val DETAILS_BUTTON = "Details"
internal const val TAKE_OFFICE_BUTTON = "Take office"
internal const val TERM_STARTS_LINE = "Your term starts tomorrow."
internal const val CARRIES_OVER_LINE = "Your record carries over: run again next year."

/** One race's shares under **Details**: [title] and a row a candidate, "Rosa 58%". */
data class RaceDetailUi(val title: String, val rows: List<String>)

/**
 * The election's results card (CTL-937): the [headline] ("Chief: Rosa (58%). Council: you (41%), Ben, Iris."), the
 * [notes] under it (a win's "Your term starts tomorrow."; a loss's "Not this year..." lines), every candidate's share
 * in [details] (shown by **Details**), and for a win the [won] seat and [termEnds] (the new term's last day) that
 * **Take office** swears in.
 */
data class ElectionResultsCard(
    val headline: String,
    val notes: List<String>,
    val details: List<RaceDetailUi>,
    val won: Seat?,
    val termEnds: Int,
    val lost: Boolean,
)

/** The oath scene's seat and the term's last day: [WorldAction.TakeOffice] makes it, its end toasts. */
data class OathUi(val seat: Seat, val termEnds: Int)

/** [percent]-less or with "(41%)". */
private fun share(name: String, percent: Int?): String = if (percent == null) name else "$name ($percent%)"

/**
 * The card for [viewer] from [result], counted on the night; [state] is the morning's (its names). The headline names
 * the Chief with their share and the council in rank order with a share only for [viewer]. A winner gets "Your term
 * starts tomorrow." and **Take office**; a candidate who lost gets "Not this year..." and their share.
 */
internal fun electionResultsCard(state: GameState, result: ElectionResult, viewer: Player): ElectionResultsCard {
    val me = Holder.Player(viewer.id)
    fun race(r: RaceResult, you: String) = r.tally.map { state.holderName(it.holder, viewer, you) to it.percent }
    val chiefWinner = result.chief.winners.firstOrNull()
    val chiefPart = chiefWinner?.let { w ->
        val pct = result.chief.tally.firstOrNull { it.holder == w }?.percent
        "${chiefTitle(state.townLevel)}: ${share(state.holderName(w, viewer), pct)}."
    }
    val councilNames = result.council.winners.map { w ->
        val pct = result.council.tally.firstOrNull { it.holder == w }?.percent.takeIf { w == me }
        share(state.holderName(w, viewer), pct)
    }
    val won = result.wonBy(me)
    val ranSeat = Seat.entries.firstOrNull { seat -> result.race(seat).tally.any { it.holder == me } }
    val lost = ranSeat != null && won == null
    val mine = ranSeat?.let { seat -> result.race(seat).tally.first { it.holder == me }.percent }
    val notes = buildList {
        when {
            won != null -> add(TERM_STARTS_LINE)

            lost -> {
                val race = result.race(ranSeat!!)
                val winners = race.winners.map { state.holderName(it, viewer) }
                val stay = race.winners.all { it is Holder.Villager }
                add(
                    if (ranSeat == Seat.CHIEF) {
                        "Not this year. ${winners.first()} ${if (stay) "stays" else "is"} ${chiefTitle(
                            state.townLevel,
                        )}."
                    } else if (stay) {
                        "Not this year. ${winners.joinedNames()} stay on the council."
                    } else {
                        "Not this year. The council: ${winners.joinedNames()}."
                    },
                )
                add("You had $mine% of the votes.")
                add(CARRIES_OVER_LINE)
            }
        }
    }
    return ElectionResultsCard(
        headline = if (lost) {
            notes.first()
        } else {
            listOfNotNull(chiefPart, "Council: ${councilNames.joinToString(", ")}.")
                .joinToString(" ")
        },
        notes = if (lost) notes.drop(1) else notes,
        details = listOf(
            RaceDetailUi(chiefTitle(state.townLevel), race(result.chief, "You").map { (n, p) -> "$n $p%" }),
            RaceDetailUi(
                "Council · ${result.council.winners.size} seats",
                race(result.council, "You").map { (n, p) -> "$n $p%" },
            ),
        ),
        won = won,
        termEnds = (result.year + 1) * GameDate.DAYS_PER_YEAR,
        lost = lost,
    )
}

/** The toast when the oath ends: "You took office: Councilor until Cool 28 next year." */
internal fun tookOfficeToast(oath: OathUi, level: TownLevel = TownLevel.VILLAGE): String =
    "You took office: ${oath.seat.titleAt(level)} until ${GameDate(oath.termEnds).dayLabel} next year."

/** Rosa's oath (CTL-937, D-1401): one beat, "Take the oath", and her welcome. Rosa speaks as the scene's villager. */
internal fun oathScene(seat: Seat): HeartScene = HeartScene(
    setting = "The Village Hall",
    opening = listOf(SceneLine(SceneSpeaker.VILLAGER, "The village has chosen. Come in, come in.")),
    beats = listOf(
        SceneBeat(
            line = "Serve the village, keep the books open, and mind the Fund. Ready?",
            replies = listOf("Take the oath"),
            better = 0,
        ),
    ),
    closingBetter = if (seat == Seat.CHIEF) "Then the village is yours to mind." else "Then welcome to the council.",
    closingOther = if (seat == Seat.CHIEF) "Then the village is yours to mind." else "Then welcome to the council.",
)

internal const val OATH_VILLAGER = "rosa"

/** The oath as a [HeartSceneUi] with Rosa across from the player; nothing is sent when it ends (the term starts anyway). */
internal fun oathSceneUi(player: Player, oath: OathUi, serial: Int): HeartSceneUi? {
    val rosa = Roster.byId(OATH_VILLAGER) ?: return null
    return HeartSceneUi(
        villagerId = rosa.id,
        name = rosa.name,
        look = rosa.id,
        playerName = player.name,
        threshold = 0,
        scene = oathScene(oath.seat),
        tint = SceneTint.Day,
        serial = serial,
        oath = oath,
    )
}
