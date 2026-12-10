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
data class ChoreResult(val chore: Chore, val done: Int, val short: Int = 0, val childId: String? = null) {
    /** True when the spouse did it; else the teen [childId] did (CTL-918). */
    val bySpouse: Boolean get() = childId == null
}

/**
 * What happened to a player at the start of the day [date] (CTL-905, [Player.morning]): the spouse's [chore], the
 * item id the pet found ([petFind], CTL-907) and each teen's chore ([teenChores], CTL-918, [ChoreResult.childId]).
 * Null on the player when nothing happened that morning.
 */
@Serializable
data class MorningSummary(
    val date: GameDate,
    val chore: ChoreResult? = null,
    val petFind: String? = null,
    val teenChores: List<ChoreResult> = emptyList(),
) {
    /** Every chore done this morning, the spouse's first, then the teens' in birth order (CTL-918). */
    val chores: List<ChoreResult> get() = listOfNotNull(chore) + teenChores
}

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
 * Why [player] can't ask their child [childId] to do [chore] on [today] (CTL-918), or null when they can:
 * [Rejection.NoSuchChild], [Rejection.MovedOut] (CTL-971), [Rejection.NotATeen] (CTL-971: a young adult who chose to
 * help at home takes chores too, [Child.isHelper]), then [choreRefusal]'s [Rejection.NoCropsToWater] and
 * [Rejection.NoAnimals]. A teen's chore needs no spouse.
 */
fun teenChoreRefusal(player: Player, chore: Chore, childId: String, today: GameDate): Rejection? {
    val child = player.family.children.firstOrNull { it.id == childId } ?: return Rejection.NoSuchChild(childId)
    return when {
        child.movedOut -> Rejection.MovedOut(childId)
        child.stage(today) != FamilyStage.TEEN && !child.isHelper(today) -> Rejection.NotATeen(childId)
        chore == Chore.WATER_CROPS && player.plots.none { it !is Plot.Empty } -> Rejection.NoCropsToWater
        chore == Chore.FEED_ANIMALS && player.animals.isEmpty() -> Rejection.NoAnimals
        else -> null
    }
}

/**
 * [Action.SetChore] with a childId (CTL-918): asks the teen [childId] to do [chore] each morning ([everyDay]) or just
 * once, after the spouse's. As the spouse's: asked before [choreTime] on a day they haven't done one, it runs at once.
 */
internal fun GameState.setTeenChore(actor: String, chore: Chore, everyDay: Boolean, childId: String): Outcome {
    val player = player(actor)
    teenChoreRefusal(player, chore, childId, date)?.let { return reject(it) }
    val asked = updatePlayer(actor) { p ->
        p.withChild(childId) { it.copy(chore = chore, choreEveryDay = everyDay) }
    }
    val child = player.family.children.first { it.id == childId }
    val today = player.clock < tunables.relationships.choreTime && child.choreDoneOn != date
    return Outcome(if (today) asked.updatePlayer(actor) { it.teenChoreDone(tunables, date, childId) } else asked)
}

private fun Player.withChild(childId: String, change: (Child) -> Child): Player =
    copy(family = family.copy(children = family.children.map { if (it.id == childId) change(it) else it }))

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
 * done ([choreDone]); then each teen with a chore does theirs (CTL-918, [teenChoreDone]), then each helper (CTL-971).
 * [Player.morning] starts the day empty and holds what they did.
 */
internal fun GameState.withChoresDone(): GameState = copy(
    players = players.map { player ->
        val spouse = player.spouse
        val afterSpouse = if (spouse?.chore != null && spouse.movedIn && spouse.choreDoneOn != date) {
            player.copy(morning = null).choreDone(tunables, date)
        } else {
            player.copy(morning = null)
        }
        val asked = afterSpouse.family.children.filter { it.chore != null && it.choreDoneOn != date }
        // CTL-971: the helpers after the teens, so they do everything the others left.
        val teens = asked.filter { it.stage(date) == FamilyStage.TEEN }
        val helpers = asked.filter { it.isHelper(date) }
        (teens + helpers).fold(afterSpouse) { p, child -> p.teenChoreDone(tunables, date, child.id) }
    },
)

/** This morning's summary to add to: [Player.morning] when it is [today]'s, else a new one. */
private fun Player.morningOf(today: GameDate): MorningSummary =
    morning?.takeIf { it.date == today } ?: MorningSummary(today)

/**
 * The teen [childId] does today's chore on [today] (CTL-918): half (rounded up) of what is left, the plots not
 * watered or the animals not fed after the spouse's chore; as the spouse would, otherwise. Just-today chores clear.
 * CTL-971: a helper ([Child.isHelper]) does all that is left. No pay, no XP.
 */
internal fun Player.teenChoreDone(t: Tunables, today: GameDate, childId: String): Player {
    val child = family.children.firstOrNull { it.id == childId } ?: return this
    val chore = child.chore ?: return this
    val left = when (chore) {
        Chore.WATER_CROPS -> plots.count { it is Plot.Growing && !it.wateredToday }
        Chore.FEED_ANIMALS -> animals.count { !it.fedToday }
    }
    val share = if (child.isHelper(today)) left else (left + 1) / 2
    val (after, result) = when (chore) {
        Chore.WATER_CROPS -> watered(t, share)
        Chore.FEED_ANIMALS -> fed(t, share)
    }
    val done = after.withChild(childId) {
        it.copy(chore = if (it.choreEveryDay) chore else null, choreDoneOn = today)
    }
    val morning = morningOf(today)
    return done.copy(morning = morning.copy(teenChores = morning.teenChores + result.copy(childId = childId)))
}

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
    return after.copy(spouse = done, morning = morningOf(today).copy(chore = result))
}

private fun Player.watered(t: Tunables, most: Int = Int.MAX_VALUE): Pair<Player, ChoreResult> {
    var player = this
    var done = 0
    plots.forEachIndexed { index, plot ->
        if (plot is Plot.Growing && !plot.wateredToday && done < most) {
            player = player.withPlot(index, plot.copy(wateredToday = true)).used(Tool.WATERING_CAN, t)
            done++
        }
    }
    return player to ChoreResult(Chore.WATER_CROPS, done)
}

private fun Player.fed(t: Tunables, most: Int = Int.MAX_VALUE): Pair<Player, ChoreResult> {
    var stock = feedGrams
    var done = 0
    var short = 0
    val herd = animals.map { animal ->
        val need = animal.feedGrams(t)
        when {
            animal.fedToday || done + short >= most -> animal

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
