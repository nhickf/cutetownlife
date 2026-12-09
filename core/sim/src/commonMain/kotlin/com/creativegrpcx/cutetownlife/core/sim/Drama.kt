package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.ItemCategory
import com.creativegrpcx.cutetownlife.core.model.Season
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import kotlinx.serialization.Serializable

/** How much politics the world plays (CTL-956, D-1404): no scandals, the usual drama, or only AI officials. */
@Serializable
enum class Politics {
    /** No scandals at all. */
    CLEAN,

    /** The offline default: scandals can happen. */
    DRAMA,

    /** Players hold no office; the AI villagers run the village. */
    AI_ONLY,
}

/** How often a house is troubled (CTL-956, D-1404): thefts and colds. */
@Serializable
enum class IncidentLevel {
    /** The default chances. */
    NORMAL,

    /** Half the chances, rounded down. */
    LOW,

    /** No incidents. */
    OFF,
}

/**
 * The world's drama settings and the incidents' numbers (CTL-956, D-1404; DECISIONS 2026-12-10). [politics] and
 * [incidents] are world settings ([Action.SetWorldDrama]). A player's first [incidentQuietDays] play days are quiet; a
 * night then rolls at most one incident: a theft at [theftChancePercent] (prevented by the door lock, halved by a dog
 * at home) that takes [theftPercent] of the most held good (1 up to [theftMaxUnits] units), or a cold at
 * [sickChancePercent] in the Rainy and Typhoon seasons plus [sickSkippedMealsPercent] after a day with no meal, which
 * lasts [sickDays] and takes [sickStamina] off the most stamina (never below [sickStaminaFloor]). Treating it at the
 * healer takes [sickTreatMinutes].
 *
 * Lost things (CTL-957): a morning's FIND request at [lostChancePercent] (LOW halves, OFF none), paying
 * [findPayMin]..[findPayMax] (whole ₱10), due in [findDueDaysMin]..[findDueDaysMax] days; finding it at the place takes
 * [findMinutes] and [findStamina] and gives [findXp] XP in the core skill.
 *
 * Scandals (CTL-958, Scandals.kt): the skim ([skimPercent], [skimDelayDays], [aiSkimChancePercent]), the SCANDAL lead
 * ([scandalLeadDays], [scandalFairPieces], [scandalStrongPieces], [scandalPayPercent]) and the hearing ([finePercent],
 * [scandalReputation], [scandalSalesDays], [scandalDemandPercent], [aiCaughtLimit]).
 */
@Serializable
data class DramaTunables(
    val politics: Politics = Politics.DRAMA,
    val incidents: IncidentLevel = IncidentLevel.NORMAL,
    val incidentQuietDays: Int = 7,
    val theftChancePercent: Int = 4,
    val theftPercent: Int = 20,
    val theftMaxUnits: Int = 10,
    val doorLockPrice: Long = 1_200,
    val sickChancePercent: Int = 2,
    val sickSkippedMealsPercent: Int = 4,
    val sickDays: Int = 2,
    val sickStamina: Int = 20,
    val sickStaminaFloor: Int = 10,
    val sickTreatMinutes: Int = 30,
    val lostChancePercent: Int = 10,
    val findPayMin: Long = 200,
    val findPayMax: Long = 400,
    val findDueDaysMin: Int = 2,
    val findDueDaysMax: Int = 3,
    val findMinutes: Int = 30,
    val findStamina: Int = 5,
    val findXp: Long = 10,
    /** A player Chief's skim takes this percent of the project's cost, rounded to ₱10 (CTL-958). */
    val skimPercent: Int = 10,
    /** A skimmed project is finished this many days later: built smaller (CTL-958). */
    val skimDelayDays: Int = 2,
    /** An AI Chief's chance (percent) to skim a project the night its cost is met (CTL-958). */
    val aiSkimChancePercent: Int = 20,
    /** A SCANDAL lead can be filed on this many days after the skim; Nora runs it herself the next morning (CTL-958). */
    val scandalLeadDays: Int = 14,
    /** Pieces of evidence a scandal story needs: [scandalFairPieces] runs it fair, [scandalStrongPieces] strong (CTL-958). */
    val scandalFairPieces: Int = 2,
    val scandalStrongPieces: Int = 3,
    /** A scandal story pays this percent of the page-one pay (CTL-958). */
    val scandalPayPercent: Int = 200,
    /** A strong hearing's fine: this percent of the skim on top of the skim returned (CTL-958). */
    val finePercent: Int = 50,
    /** A player official's reputation loss at the hearing, never below 0 (CTL-958). */
    val scandalReputation: Int = 15,
    /** Days after the hearing a player official's stall buyers stay at [scandalDemandPercent] (CTL-958). */
    val scandalSalesDays: Int = 7,
    val scandalDemandPercent: Int = 80,
    /** An AI official caught this many times doesn't run or sit again from the year's end (CTL-958). */
    val aiCaughtLimit: Int = 2,
)

/**
 * A cold (CTL-956): the player is sick from the day [since] to the day [until] ([GameDate.day] numbering); it clears
 * the night [until] ends, so the next morning the most stamina is back.
 */
@Serializable
data class Sickness(val since: Int, val until: Int)

/** What a thief took from a house in the night (CTL-956): [units] of [itemId], from the chest when [fromChest]. */
@Serializable
data class Theft(val itemId: String, val units: Long, val fromChest: Boolean)

/** One night's chances, in percent, for one player (CTL-956): a theft, then a cold. */
internal data class IncidentChances(val theft: Int, val sick: Int)

/** Salt of the incidents' own stream (CTL-956): never the game's. */
private const val INCIDENT_STREAM = 0x1BC1_D3E7

/** The seed of [playerId]'s incident roll on the night of [day]: the world seed, the day and the player only. */
internal fun GameState.incidentSeed(day: Int, playerId: String): Int =
    mix(mix(mix(worldSeed, INCIDENT_STREAM), day), playerId.fold(INCIDENT_STREAM) { h, c -> h * 31 + c.code })

/** True for goods a thief takes: not a tool and not jewelry (CTL-956). Cash and furniture aren't inventory items. */
internal fun stealable(itemId: String): Boolean {
    val item = Catalog.all.firstOrNull { it.id == itemId } ?: return false
    return item.category != ItemCategory.TOOL && item.category != ItemCategory.JEWELRY
}

/** The goods in [this] a thief takes, with their units. */
private fun Inventory.stealableTotals(): Map<String, Long> = totals.filter { (id, units) -> units > 0 && stealable(id) }

/**
 * The night's chances for [player] on a night of [season] (CTL-956). Theft: [DramaTunables.theftChancePercent] when
 * the player holds goods a thief takes (chest or bag) and has no door lock, halved (rounded down) by a dog at home;
 * a cold: [DramaTunables.sickChancePercent] in a Rainy or Typhoon season plus [DramaTunables.sickSkippedMealsPercent]
 * when no meal was eaten today, 0 while sick. [IncidentLevel.LOW] halves each (rounded down), OFF gives 0.
 */
internal fun Tunables.incidentChances(player: Player, season: Season): IncidentChances {
    if (drama.incidents == IncidentLevel.OFF) return IncidentChances(0, 0)
    val goods = player.storage.stealableTotals().isNotEmpty() || player.inventory.stealableTotals().isNotEmpty()
    var theft = if (goods && !player.doorLock) drama.theftChancePercent else 0
    val dog = player.pet?.let { it.kind == PetKind.DOG && !it.atPilar } == true
    if (dog) theft /= 2
    val stormy = season == Season.RAINY || season == Season.TYPHOON
    var sick = if (player.sick != null) {
        0
    } else {
        (if (stormy) drama.sickChancePercent else 0) +
            (if (player.mealsToday == 0) drama.sickSkippedMealsPercent else 0)
    }
    if (drama.incidents == IncidentLevel.LOW) {
        theft /= 2
        sick /= 2
    }
    return IncidentChances(theft, sick)
}

/** What the incidents did on one night: the state after, each player's theft and new cold. */
internal data class IncidentsNight(
    val state: GameState,
    val thefts: Map<String, Theft>,
    val sicknesses: Map<String, Sickness>,
)

/**
 * The night's incidents ([NightStep.INCIDENTS], CTL-956) on the night of [tonight]. First every cold whose
 * [Sickness.until] has come clears. Then, unless incidents are Off, for each human player past their first
 * [DramaTunables.incidentQuietDays] play days, one roll from [incidentSeed] (0..99): below the theft chance a theft,
 * below theft plus cold chance a cold, else nothing, so at most one incident a player.
 */
internal fun GameState.incidentsNight(tonight: GameDate): IncidentsNight {
    val thefts = mutableMapOf<String, Theft>()
    val sicknesses = mutableMapOf<String, Sickness>()
    val after = players.map { player ->
        var current = player
        if (current.sick != null && current.sick!!.until <= tonight.day) current = current.copy(sick = null)
        val quiet = current.playDay(tonight.day) <= tunables.drama.incidentQuietDays
        if (!current.human || quiet || tunables.drama.incidents == IncidentLevel.OFF) return@map current
        val chances = tunables.incidentChances(current, tonight.season)
        val roll = SeededRandom(incidentSeed(tonight.day, current.id)).nextInt(0, 100)
        when {
            roll < chances.theft -> stolenFrom(current)?.let { (robbed, theft) ->
                thefts[current.id] = theft
                current = robbed
            }

            roll < chances.theft + chances.sick -> {
                val cold = Sickness(since = tonight.day + 1, until = tonight.day + tunables.drama.sickDays)
                sicknesses[current.id] = cold
                current = current.copy(sick = cold)
            }
        }
        current
    }
    return IncidentsNight(copy(players = after), thefts, sicknesses)
}

/**
 * The player after a thief came, with what was taken, or null when there is nothing to take: the chest's goods when
 * it holds any a thief takes, else the bag's. The good held in most units (ties: the lowest id) loses
 * [DramaTunables.theftPercent] of its units, rounded down, at least 1 and at most [DramaTunables.theftMaxUnits],
 * oldest first.
 */
private fun GameState.stolenFrom(player: Player): Pair<Player, Theft>? {
    val fromChest = player.storage.stealableTotals().isNotEmpty()
    val source = if (fromChest) player.storage else player.inventory
    val (itemId, held) = source.stealableTotals().entries
        .sortedWith(compareByDescending<Map.Entry<String, Long>> { it.value }.thenBy { it.key })
        .firstOrNull() ?: return null
    val drama = tunables.drama
    val units = (held * drama.theftPercent / 100).coerceAtLeast(1).coerceAtMost(drama.theftMaxUnits.toLong())
        .coerceAtMost(held)
    val left = source.take(itemId, units).first
    val robbed = if (fromChest) player.copy(storage = left) else player.copy(inventory = left)
    return robbed to Theft(itemId, units, fromChest)
}

/** [Action.SetWorldDrama]: the world's [DramaTunables.politics] and [DramaTunables.incidents], humans only, no clock. */
internal fun GameState.setWorldDrama(actor: String, politics: Politics?, incidents: IncidentLevel?): Outcome =
    if (!player(actor).human) {
        reject(Rejection.HumansOnly)
    } else {
        val drama = tunables.drama
        val changed = drama.copy(politics = politics ?: drama.politics, incidents = incidents ?: drama.incidents)
        Outcome(copy(tunables = tunables.copy(drama = changed)))
    }

/**
 * [Action.TreatSickness] at the healer, anywhere: [NotSick][Rejection.NotSick], then
 * [NotEnoughCash][Rejection.NotEnoughCash] (a cold is no emergency: no debt), then the errand of
 * [DramaTunables.sickTreatMinutes] (no stamina) that pays the healer's fee ([healerFee], [MoneyFlow.HILOT]) and
 * clears the cold. The stamina isn't refilled.
 */
internal fun GameState.treatSickness(actor: String): Outcome {
    val player = player(actor)
    if (player.sick == null) return reject(Rejection.NotSick)
    val fee = tunables.healerFee(netWorth(actor))
    if (player.cash < fee) return reject(Rejection.NotEnoughCash(needed = fee, available = player.cash))
    return spend(Cost(tunables.drama.sickTreatMinutes, 0), actor) {
        it.copy(cash = it.cash - fee, sick = null).flow(MoneyFlow.HILOT, -fee)
    }
}
