package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import kotlinx.serialization.Serializable

/**
 * A chore a moved-in spouse does at 06:00 (D-1303's "A daily chore", DECISIONS 2026-12-08 CTL-905). CTL-903 names it
 * for the words; CTL-905 adds the rules ([Action.SetChore], the morning step [withChoresDone]). Mind the stall waits
 * for M4's helpers.
 */
@Serializable
enum class Chore {
    /** Water every planted plot that isn't watered, with the player's watering can. */
    WATER_CROPS,

    /** Feed the herd from the player's feed stock. */
    FEED_ANIMALS,
}

/**
 * What the spouse's chore did this morning (CTL-905, [MorningSummary.chore]): [done] plots watered or animals fed, and
 * [short] the ones left because something lacked (animals the feed stock couldn't cover; plots: none, the can never
 * runs out). A rainy morning leaves the plots watered already, so WATER_CROPS does 0.
 */
@Serializable
data class ChoreResult(val chore: Chore, val done: Int, val short: Int = 0)

/**
 * What happened to a player at the start of the day [date] (CTL-905, [Player.morning]): the spouse's [chore], and the
 * item id the pet found ([petFind], CTL-907). Null on the player when nothing happened that morning.
 */
@Serializable
data class MorningSummary(val date: GameDate, val chore: ChoreResult? = null, val petFind: String? = null)

/** When the spouse does the chore: [RelationshipTunables.choreHour] (06:00). Set from then on, it runs tomorrow. */
val RelationshipTunables.choreTime: Clock get() = Clock.at(choreHour, 0)

/** Why [player] can't ask the spouse to do [chore] (CTL-905), or null when they can. */
fun choreRefusal(player: Player, chore: Chore): Rejection? {
    val spouse = player.spouse ?: return Rejection.NotMarried
    return when {
        !spouse.movedIn -> Rejection.NotMovedIn(spouse.villagerId)
        chore == Chore.WATER_CROPS && player.plots.none { it !is Plot.Empty } -> Rejection.NoCropsToWater
        chore == Chore.FEED_ANIMALS && player.animals.isEmpty() -> Rejection.NoAnimals
        else -> null
    }
}

/**
 * [Action.SetChore]: asks the moved-in spouse to do [chore] each morning ([everyDay]) or just once (CTL-905). No clock.
 * The chore runs at [choreTime]: set before then on a day the spouse hasn't done one yet, it runs at once as today's;
 * else tomorrow morning. One chore a day.
 */
internal fun GameState.setChore(actor: String, chore: Chore, everyDay: Boolean): Outcome {
    val player = player(actor)
    choreRefusal(player, chore)?.let { return reject(it) }
    val asked = updatePlayer(actor) {
        it.copy(spouse = it.spouse!!.copy(chore = chore, choreEveryDay = everyDay))
    }
    val today = player.clock < tunables.relationships.choreTime && player.spouse!!.choreDoneOn != date
    return Outcome(if (today) asked.updatePlayer(actor) { it.choreDone(tunables, date) } else asked)
}

/**
 * [Action.Separate]: the spouse leaves (CTL-905): [Player.spouse] cleared, the friendship kept but no longer
 * [Friendship.married]; no money or reputation lost, the spouse's plant stays in the box. No clock.
 */
internal fun GameState.separate(actor: String): Outcome {
    val spouse = player(actor).spouse ?: return reject(Rejection.NotMarried)
    return Outcome(
        updatePlayer(actor) {
            val friendship = it.friendshipWith(spouse.villagerId).copy(married = false)
            it.copy(spouse = null, friendship = it.friendship + (spouse.villagerId to friendship))
        },
    )
}

/**
 * The morning's chores (CTL-905), after the night and the rain: every player whose moved-in spouse has a chore gets it
 * done ([choreDone]); everyone else's [Player.morning] starts the day empty.
 */
internal fun GameState.withChoresDone(): GameState = copy(
    players = players.map { player ->
        val spouse = player.spouse
        if (spouse?.chore != null && spouse.movedIn && spouse.choreDoneOn != date) {
            player.choreDone(tunables, date)
        } else {
            player.copy(morning = null)
        }
    },
)

/**
 * The spouse does today's chore on [today]: WATER_CROPS waters every growing plot not watered yet (the can wears as
 * the player's would; no stamina, clock or XP); FEED_ANIMALS feeds each hungry animal in turn while the feed stock
 * covers it (corn stays in the bag). Just-today chores clear after.
 */
private fun Player.choreDone(t: Tunables, today: GameDate): Player {
    val spouse = spouse ?: return this
    val chore = spouse.chore ?: return this
    val (after, result) = when (chore) {
        Chore.WATER_CROPS -> watered(t)
        Chore.FEED_ANIMALS -> fed(t)
    }
    val done = spouse.copy(
        chore = if (spouse.choreEveryDay) chore else null,
        choreDoneOn = today,
    )
    return after.copy(spouse = done, morning = MorningSummary(today, result))
}

private fun Player.watered(t: Tunables): Pair<Player, ChoreResult> {
    var player = this
    var done = 0
    plots.forEachIndexed { index, plot ->
        if (plot is Plot.Growing && !plot.wateredToday) {
            player = player.withPlot(index, plot.copy(wateredToday = true)).used(Tool.WATERING_CAN, t)
            done++
        }
    }
    return player to ChoreResult(Chore.WATER_CROPS, done)
}

private fun Player.fed(t: Tunables): Pair<Player, ChoreResult> {
    var stock = feedGrams
    var done = 0
    var short = 0
    val herd = animals.map { animal ->
        val need = animal.feedGrams(t)
        when {
            animal.fedToday -> animal

            need <= stock -> {
                stock -= need
                done++
                animal.copy(fedToday = true)
            }

            else -> {
                short++
                animal
            }
        }
    }
    return copy(animals = herd, feedGrams = stock) to ChoreResult(Chore.FEED_ANIMALS, done, short)
}
