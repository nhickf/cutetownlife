package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.render.Interactable
import com.creativegrpcx.cutetownlife.core.render.MapSprite
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Plaque
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Rank
import com.creativegrpcx.cutetownlife.core.sim.Tunables
import com.creativegrpcx.cutetownlife.core.sim.plaqueHolders
import com.creativegrpcx.cutetownlife.core.ui.COMING_LATER
import com.creativegrpcx.cutetownlife.core.ui.earnedBy
import com.creativegrpcx.cutetownlife.core.ui.plaqueMorningLine
import com.creativegrpcx.cutetownlife.core.ui.plaqueWhoLine
import com.creativegrpcx.cutetownlife.core.ui.rankUpLine
import com.creativegrpcx.cutetownlife.core.ui.title

/** The map object kind of the Hall of Fame on the plaza (CTL-949, `use: halloffame`). */
internal const val HALL_OF_FAME = "halloffame"

/** The wall's sprite while the object is a placeholder on the map (CTL-949, CTL-913; our art v12). */
internal const val HALL_OF_FAME_SPRITE = "Prop/Hall of Fame"

/** The sheet's title. */
internal const val HALL_OF_FAME_TITLE = "Hall of Fame"

/** A plaque nobody holds yet, on the Everyone tab. */
internal const val NOBODY_YET = "Nobody yet"

/** A plaque the viewer doesn't hold yet, on the Yours tab. */
internal const val NOT_YET = "Not yet"

/** The Hall's wall drawn while it is a placeholder (CTL-949): each `use: halloffame` object marked `placeholder`. */
internal fun hallOfFameSprites(interactables: List<Interactable>): List<MapSprite> =
    interactables.filter { it.kind == HALL_OF_FAME && it.properties["placeholder"] == "true" }.map {
        MapSprite(it.id, it.name, HALL_OF_FAME_SPRITE, it.rect)
    }

/** The Hall of Fame's tabs (CTL-949). */
enum class HallTab(val label: String) {
    Everyone("Everyone"),
    Yours("Yours"),
}

/** What the player chose on the Hall of Fame: the [tab] and the [plaque] opened for who and when (null: the list). */
data class HallOfFameView(val tab: HallTab = HallTab.Everyone, val plaque: Plaque? = null)

/**
 * One plaque's row: its [title] and [earnedBy], the [status] line (who and when, "Nobody yet", "Not yet" or
 * "Coming later"); [held] is false for a dimmed row (nobody yet, not yours yet, coming later).
 */
data class PlaqueRowUi(
    val plaque: Plaque,
    val title: String,
    val earnedBy: String,
    val status: String,
    val held: Boolean,
    val comingLater: Boolean,
)

/** An opened plaque: every holder's line, earliest first ([lines] says "Coming later" or "Nobody yet" when none). */
data class PlaqueDetailUi(val plaque: Plaque, val title: String, val earnedBy: String, val lines: List<String>)

/** The Hall of Fame's sheet (CTL-949): the [tab], a row a plaque in enum order, and the [open] plaque's detail. */
data class HallOfFameUi(val tab: HallTab, val rows: List<PlaqueRowUi>, val open: PlaqueDetailUi?)

/** Every holder's line of [plaque], earliest first: "Mara · Rainy 9, year 1", "You · ..." for [viewer]. */
private fun GameState.holderLines(viewer: Player, plaque: Plaque): List<String> =
    plaqueHolders(plaque).map { (player, day) ->
        plaqueWhoLine(if (player.id == viewer.id) "You" else player.name, GameDate(day))
    }

/**
 * The Hall of Fame as [viewer] sees it with [view]'s choice (CTL-949): read only, from [Player.plaques] of every player
 * ([plaqueHolders]). Everyone: the first holder and how many more; Yours: your day or "Not yet".
 */
fun GameState.hallOfFameSheet(viewer: Player, view: HallOfFameView): HallOfFameUi {
    val rows = Plaque.entries.map { plaque ->
        val holders = holderLines(viewer, plaque)
        val mine = viewer.plaques[plaque]
        val (status, held) = when {
            plaque.comingLater -> COMING_LATER to false

            view.tab == HallTab.Yours ->
                if (mine != null) plaqueWhoLine("You", GameDate(mine)) to true else NOT_YET to false

            holders.isEmpty() -> NOBODY_YET to false

            holders.size == 1 -> holders.first() to true

            else -> "${holders.first()} · +${holders.size - 1} more" to true
        }
        PlaqueRowUi(plaque, plaque.title(), plaque.earnedBy(), status, held, plaque.comingLater)
    }
    val open = view.plaque?.let { plaque ->
        val lines = holderLines(viewer, plaque)
        PlaqueDetailUi(
            plaque,
            plaque.title(),
            plaque.earnedBy(),
            if (plaque.comingLater) listOf(COMING_LATER) else lines.ifEmpty { listOf(NOBODY_YET) },
        )
    }
    return HallOfFameUi(view.tab, rows, open)
}

/**
 * The morning card with a line for the rank reached last night first (CTL-994): Village Tycoon's line names its
 * plaque, so [withPlaques] leaves the Tycoon plaque's own line out that morning.
 */
internal fun MorningCard.withRankUp(rank: Rank?, tunables: Tunables): MorningCard {
    if (rank == null) return this
    val line = rankUpLine(rank, tunables.government.town.pesosFor(rank) ?: 0L)
    return copy(today = (listOf(line) + today).take(MORNING_LINES))
}

/** The morning card with a line for each plaque [earned] last night first (CTL-949), within the card's lines. */
internal fun MorningCard.withPlaques(earned: List<Plaque>): MorningCard {
    if (earned.isEmpty()) return this
    return copy(today = (earned.map(::plaqueMorningLine) + today).take(MORNING_LINES))
}
