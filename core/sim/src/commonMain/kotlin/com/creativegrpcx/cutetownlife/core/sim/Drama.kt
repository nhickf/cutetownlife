package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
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
 *
 * Fire (CTL-965): the night's third incident, after theft and a cold, only with a placed kitchen counter and no
 * extinguisher: [fireChancePercent], plus [fireDryPercent] in the Dry season and [fireCookedPercent] after a day of
 * cooking. It scorches the kitchen ([Player.scorched]): no cooking and [scorchStamina] off the most stamina until
 * [Action.RepairKitchen] ([fireRepairPesos], [fireRepairMinutes]); the extinguisher costs [extinguisherPrice].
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
    /** A kitchen fire's chance (percent) a night for a human with a placed kitchen counter (CTL-965). */
    val fireChancePercent: Int = 1,
    /** ...plus this in the Dry season (CTL-965). */
    val fireDryPercent: Int = 1,
    /** ...plus this when the player cooked that day ([Player.cookedOn], CTL-965). */
    val fireCookedPercent: Int = 2,
    /** The fire extinguisher at the Hardware Store ([Upgrade.FIRE_EXTINGUISHER], CTL-965): no fire again. */
    val extinguisherPrice: Long = 800,
    /** A scorched kitchen takes this off the most stamina (with a cold too, never below [sickStaminaFloor]; CTL-965). */
    val scorchStamina: Int = 10,
    /** [Action.RepairKitchen] at the Hardware Store: an errand of [fireRepairMinutes] for [fireRepairPesos] (CTL-965). */
    val fireRepairMinutes: Int = 30,
    val fireRepairPesos: Long = 500,
    /** Health [healthFeeLevel] (CTL-1034): your healer fees ([healerFeeFor]) × [healthFeePercent], half up. */
    val healthFeeLevel: Int = 2,
    val healthFeePercent: Int = 80,
    /** Health [healthColdLevel] (CTL-1034): your colds last [healthColdDaysLess] nights less, at least one. */
    val healthColdLevel: Int = 3,
    val healthColdDaysLess: Int = 1,
    /** Health [healthDeskLevel] (CTL-1034): a Health desk shift pays × [healthDeskPayPercent], half up. */
    val healthDeskLevel: Int = 5,
    val healthDeskPayPercent: Int = 120,
    /** Health [healthWakeLevel] (CTL-1034): the healer wakes you with [healthWakeBonus] more stamina, up to the most. */
    val healthWakeLevel: Int = 7,
    val healthWakeBonus: Int = 10,
)

/**
 * A cold (CTL-956): the player is sick from the day [since] to the day [until] ([GameDate.day] numbering); it clears
 * the night [until] ends, so the next morning the most stamina is back.
 */
@Serializable
data class Sickness(val since: Int, val until: Int)

/**
 * A scorched kitchen (CTL-965): a kitchen fire in the night before the day [since] ([GameDate.day] numbering). While
 * set, [Action.Cook] refuses [Rejection.KitchenScorched] and [maxStamina] is [DramaTunables.scorchStamina] lower; it
 * stays until [Action.RepairKitchen].
 */
@Serializable
data class Scorch(val since: Int)

/** What a thief took from a house in the night (CTL-956): [units] of [itemId], from the chest when [fromChest]. */
@Serializable
data class Theft(val itemId: String, val units: Long, val fromChest: Boolean)

/** One night's chances, in percent, for one player (CTL-956): a theft, then a cold, then a kitchen fire (CTL-965). */
internal data class IncidentChances(val theft: Int, val sick: Int, val fire: Int = 0)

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
 * when no meal was eaten today, 0 while sick. A kitchen fire (CTL-965): only with a placed kitchen counter, no
 * extinguisher and the kitchen not scorched already: [DramaTunables.fireChancePercent], plus
 * [DramaTunables.fireDryPercent] in the Dry season and [DramaTunables.fireCookedPercent] when the player cooked on
 * [day] ([Player.cookedOn]). A [polluted] river (CTL-1026) adds [GrowingPainsTunables.pollutionSickPercent] to the
 * cold's. [IncidentLevel.LOW] halves each (rounded down), OFF gives 0. From [TownLevel.TOWN] ([townLevel], CTL-1032)
 * the police take the theft chance × [TownTunables.policeTheftPercent] and the firefighters the fire's ×
 * [TownTunables.firefighterFirePercent], rounded down, after LOW's halving.
 */
internal fun Tunables.incidentChances(
    player: Player,
    season: Season,
    day: Int = -1,
    polluted: Boolean = false,
    townLevel: TownLevel = TownLevel.VILLAGE,
): IncidentChances {
    if (drama.incidents == IncidentLevel.OFF) return IncidentChances(0, 0, 0)
    val goods = player.storage.stealableTotals().isNotEmpty() || player.inventory.stealableTotals().isNotEmpty()
    var theft = if (goods && !player.doorLock) drama.theftChancePercent else 0
    val dog = player.pet?.let { it.kind == PetKind.DOG && !it.atPilar } == true
    if (dog) theft /= 2
    val stormy = season == Season.RAINY || season == Season.TYPHOON
    var sick = if (player.sick != null) {
        0
    } else {
        (if (stormy) drama.sickChancePercent else 0) +
            (if (player.mealsToday == 0) drama.sickSkippedMealsPercent else 0) +
            if (polluted) government.town.pains.pollutionSickPercent else 0
    }
    var fire = if (player.hasKitchen() && !player.extinguisher && player.scorched == null) {
        drama.fireChancePercent + (if (season == Season.DRY) drama.fireDryPercent else 0) +
            if (player.cookedOn == day) drama.fireCookedPercent else 0
    } else {
        0
    }
    if (drama.incidents == IncidentLevel.LOW) {
        theft /= 2
        sick /= 2
        fire /= 2
    }
    if (townLevel >= TownLevel.TOWN) {
        theft = theft * government.town.policeTheftPercent / 100
        fire = fire * government.town.firefighterFirePercent / 100
    }
    return IncidentChances(theft, sick, fire)
}

/** What the incidents did on one night: the state after, each player's theft, new cold and kitchen fire. */
internal data class IncidentsNight(
    val state: GameState,
    val thefts: Map<String, Theft>,
    val sicknesses: Map<String, Sickness>,
    val fires: Set<String> = emptySet(),
)

/**
 * The night's incidents ([NightStep.INCIDENTS], CTL-956) on the night of [tonight]. First every cold whose
 * [Sickness.until] has come clears. Then, unless incidents are Off, for each human player past their first
 * [DramaTunables.incidentQuietDays] play days, one roll from [incidentSeed] (0..99): below the theft chance a theft,
 * below theft plus cold chance a cold, below those plus the fire chance a kitchen fire (CTL-965), else nothing, so at
 * most one incident a player; a polluted river ([polluted], CTL-1026) raises the cold's chance. A Watch patrol worked
 * today ([Post.WATCH], CTL-967) keeps every thief away tonight and a health desk shift ([Post.HEALTH_WORKER]) every
 * cold.
 */
internal fun GameState.incidentsNight(tonight: GameDate): IncidentsNight {
    val thefts = mutableMapOf<String, Theft>()
    val sicknesses = mutableMapOf<String, Sickness>()
    val fires = mutableSetOf<String>()
    val watch = postWorked(Post.WATCH, tonight.day)
    val healthDesk = postWorked(Post.HEALTH_WORKER, tonight.day)
    val polluted = polluted()
    val after = players.map { player ->
        var current = player
        if (current.sick != null && current.sick!!.until <= tonight.day) current = current.copy(sick = null)
        val quiet = current.playDay(tonight.day) <= tunables.drama.incidentQuietDays
        if (!current.human || quiet || tunables.drama.incidents == IncidentLevel.OFF) return@map current
        val chances = tunables.incidentChances(current, tonight.season, tonight.day, polluted, townLevel).let {
            // The posts' guards (CTL-967): a Watch patrol today stops thefts, a health desk shift colds.
            it.copy(
                theft = if (watch) 0 else it.theft,
                sick = if (healthDesk) 0 else it.sick,
            )
        }
        val roll = SeededRandom(incidentSeed(tonight.day, current.id)).nextInt(0, 100)
        when {
            roll < chances.theft -> stolenFrom(current)?.let { (robbed, theft) ->
                thefts[current.id] = theft
                current = robbed
            }

            roll < chances.theft + chances.sick -> {
                val cold = Sickness(since = tonight.day + 1, until = tonight.day + tunables.coldDays(current))
                sicknesses[current.id] = cold
                current = current.copy(sick = cold)
            }

            roll < chances.theft + chances.sick + chances.fire -> {
                fires += current.id
                current = current.copy(scorched = Scorch(since = tonight.day + 1))
            }
        }
        current
    }
    return IncidentsNight(copy(players = after), thefts, sicknesses, fires)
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
 * [DramaTunables.sickTreatMinutes] (no stamina) that pays the healer's fee ([healerFeeFor], [MoneyFlow.HILOT]) and
 * clears the cold. The stamina isn't refilled.
 */
internal fun GameState.treatSickness(actor: String): Outcome {
    val player = player(actor)
    if (player.sick == null) return reject(Rejection.NotSick)
    val fee = healerFeeFor(actor)
    if (player.cash < fee) return reject(Rejection.NotEnoughCash(needed = fee, available = player.cash))
    return spend(Cost(tunables.drama.sickTreatMinutes, 0), actor) {
        it.copy(cash = it.cash - fee, sick = null).flow(MoneyFlow.HILOT, -fee)
    }
}

/** True while the Hardware Store takes a visit of [minutes] starting at [clock] (it opens, and it ends by closing). */
private fun Tunables.hardwareStoreOpenFor(clock: Clock, minutes: Int): Boolean =
    clock >= hardwareOpens && clock.minutes + minutes <= hardwareCloses.minutes

/** What [Action.RepairKitchen] costs today: [DramaTunables.fireRepairPesos] after inflation (CTL-965). */
fun GameState.kitchenRepairPrice(): Long = inflated(tunables.drama.fireRepairPesos)

/**
 * [Action.RepairKitchen] at the Hardware Store (CTL-965): [NotScorched][Rejection.NotScorched], then
 * [HardwareStoreClosed][Rejection.HardwareStoreClosed] (in its hours, the errand of [DramaTunables.fireRepairMinutes]
 * ending by closing), then [NotEnoughCash][Rejection.NotEnoughCash] (no debt), then [TooLate][Rejection.TooLate] from
 * the clock; the errand pays [kitchenRepairPrice] ([MoneyFlow.REPAIRS]), no stamina, and clears [Player.scorched] at
 * once. The stamina isn't refilled.
 */
internal fun GameState.repairKitchen(actor: String): Outcome {
    val player = player(actor)
    val minutes = tunables.drama.fireRepairMinutes
    val price = kitchenRepairPrice()
    return when {
        player.scorched == null -> reject(Rejection.NotScorched)

        !tunables.hardwareStoreOpenFor(player.clock, minutes) -> reject(Rejection.HardwareStoreClosed)

        player.cash < price -> reject(Rejection.NotEnoughCash(needed = price, available = player.cash))

        else -> spend(Cost(minutes, 0), actor) {
            it.copy(cash = it.cash - price, scorched = null).flow(MoneyFlow.REPAIRS, -price)
        }
    }
}
