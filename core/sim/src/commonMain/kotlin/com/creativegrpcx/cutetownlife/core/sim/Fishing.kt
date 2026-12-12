package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.ItemUnit
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import kotlin.math.roundToLong
import kotlinx.serialization.Serializable

/** Where a line is cast (Design Review F1): each spot has its own level, hours and catch table ([FishingSpotRules]). */
@Serializable
enum class FishingSpot {
    /** The village pond: from day 1, 05:00–02:00. */
    POND,

    /** The river, from the small bangka: Fishing 2, 05:00–19:00. Crab traps are set here too. */
    RIVER,

    /** The coast and the pier: closed until the [TownProject.FISHING_PIER] is built; any hour. */
    COAST,

    /** Deep sea, from a motor bangka trip ([Action.DeepSeaTrip]): Fishing 8. */
    DEEP_SEA,
}

/**
 * A town project (CTL-932: the Village level's list, in the AI Chief's order, [GovernmentTunables.projectOrder]); a
 * finished one is in [GameState.projects] for good. Saved by name, so older saves keep the two first values.
 */
@Serializable
enum class TownProject {
    /** "Road repair": opens the quarry and the cave (CTL-703, [Action.GoToQuarry]). */
    QUARRY_ROAD,

    /** The waiting shed by the jeep stop. */
    WAITING_SHED,

    /** Opens the coast and the pier for fishing ([FishingSpot.COAST]). */
    FISHING_PIER,

    /** The basketball court. */
    BASKETBALL_COURT,

    /** The covered market. */
    COVERED_MARKET,

    /** The health center. */
    HEALTH_CENTER,

    /** The public school. */
    PUBLIC_SCHOOL,

    /** "Central park", a legacy project (CTL-997): open from Town and year 2 ([legacyOpen]). */
    CENTRAL_PARK,

    /** "Our own festival", a legacy project (CTL-997). */
    OWN_FESTIVAL,

    /** "Founder's statue", a legacy project (CTL-997). */
    FOUNDERS_STATUE,

    /** "Sports fest court", a legacy project (CTL-997). */
    SPORTS_COURT,

    /** "Beach resort", a legacy project (CTL-997). */
    BEACH_RESORT,

    /** "New terminal", a City project (CTL-1024): open only at City level; ends traffic (CTL-1025). */
    NEW_TERMINAL,

    /** "Waste facility", a City project (CTL-1024): ends pollution (CTL-1026). */
    WASTE_FACILITY,

    /** "Affordable housing", a City project (CTL-1024): ends rising costs ([risingCosts]). */
    AFFORDABLE_HOUSING,
}

/** How a cast was timed: by the mini-game's [Score], or [Auto] (normal quality only). */
@Serializable
sealed interface CastTiming {
    /** No mini-game: a bite lands at normal quality. */
    @Serializable
    data object Auto : CastTiming

    /** The mini-game's score, 0..100; [FishingTunables.perfectScore] and above is a perfect catch. */
    @Serializable
    data class Score(val value: Int) : CastTiming
}

/**
 * One row of a spot's catch table: [itemId] on a bite, chosen by [weightPercent] among the rows open to the player
 * (from Fishing [fromLevel], and from [nightFrom] on the clock when it is set), [minGrams]..[maxGrams] a fish. A
 * [rare] row gets the fisher's perk ([FishingTunables.rarePerkPercent]).
 */
@Serializable
data class CatchEntry(
    val itemId: String,
    val weightPercent: Int,
    val minGrams: Long,
    val maxGrams: Long,
    val fromLevel: Int = 1,
    val nightFrom: Clock? = null,
    val rare: Boolean = false,
)

/** A spot's rules: from Fishing [level], casts that start at [opens] or later and end by [closes]; its [catches]. */
@Serializable
data class FishingSpotRules(val level: Int, val opens: Clock, val closes: Clock, val catches: List<CatchEntry>)

/**
 * Fishing's numbers ([Tunables.fishing], Design Review F1). A cast is [castCost]; it bites at the rod tier's
 * [biteChanceByTier] (tier 1 first), [baitBitePercent] more with bait ([baitPrice] a piece at the cooperative). A
 * timing score of [perfectScore] or more lands silver or gold and [perfectBonusXp] more XP. The fisher starts with
 * [fisherStartingCash]; its perk adds [rarePerkPercent] to a rare row's weight. The tier 2 rod costs [rodTier2Price].
 * Crab traps: from Fishing [trapLevel], [trapPrice] each, at most [maxTraps]; setting or collecting is [trapCost];
 * each trap set holds a crab ([trapCrabMinGrams]..[trapCrabMaxGrams]) the next morning at [trapCrabPercent]. A deep-sea
 * trip costs [deepSeaTripPrice] and keeps the player at sea for [deepSeaTripMinutes]. Every catch's grams, a trap's
 * crab too, are [fishKgPercent] of the grams rolled in its row's range (CTL-702, CTL-802: back-solved so the careful fisher
 * lands inside Roles even per day).
 */
@Serializable
data class FishingTunables(
    val fisherStartingCash: Long = 3_000,
    val castCost: Cost = Cost(minutes = 20, stamina = 8),
    val biteChanceByTier: List<Int> = listOf(60, 70, 80),
    val baitBitePercent: Int = 15,
    val baitPrice: Long = 5,
    val perfectScore: Int = 90,
    val perfectBonusXp: Int = 5,
    val rarePerkPercent: Int = 5,
    val rodTier2Price: Long = 800,
    val trapLevel: Int = 5,
    val trapPrice: Long = 400,
    val maxTraps: Int = 4,
    val trapCost: Cost = Cost(minutes = 10, stamina = 3),
    val trapCrabPercent: Int = 40,
    val trapCrabMinGrams: Long = 300,
    val trapCrabMaxGrams: Long = 600,
    val deepSeaTripPrice: Long = 300,
    val deepSeaTripMinutes: Int = 120,
    val fishKgPercent: Int = 110,
    val spots: Map<FishingSpot, FishingSpotRules> = mapOf(
        FishingSpot.POND to FishingSpotRules(
            level = 1,
            opens = Clock.DAY_START,
            closes = Clock.DAY_END,
            catches = listOf(CatchEntry(ItemIds.TILAPIA, 100, 300, 800)),
        ),
        FishingSpot.RIVER to FishingSpotRules(
            level = 2,
            opens = Clock.DAY_START,
            closes = Clock.at(19, 0),
            catches = listOf(
                CatchEntry(ItemIds.MILKFISH, 70, 500, 1_500),
                CatchEntry(ItemIds.TILAPIA, 30, 300, 800),
            ),
        ),
        FishingSpot.COAST to FishingSpotRules(
            level = 1,
            opens = Clock.DAY_START,
            closes = Clock.DAY_END,
            catches = listOf(
                CatchEntry(ItemIds.ROUND_SCAD, 70, 200, 500),
                // Squid at night from Fishing 4; its share of a night's bites is the dev's number (CTL-701).
                CatchEntry(ItemIds.SQUID, 30, 300, 800, fromLevel = 4, nightFrom = Clock.at(18, 0), rare = true),
            ),
        ),
        FishingSpot.DEEP_SEA to FishingSpotRules(
            level = 8,
            opens = Clock.DAY_START,
            closes = Clock.at(14, 0),
            catches = listOf(
                CatchEntry(ItemIds.TUNA, 99, 1_000, 4_000),
                CatchEntry(ItemIds.GIANT_GROUPER, 1, 1_000, 1_000, fromLevel = 9, rare = true),
            ),
        ),
    ),
)

/** Grams of one fish of one quality not yet a whole kg ([FishingGear.creel]); they join the bag as whole kg. */
@Serializable
data class CreelEntry(val itemId: String, val quality: Quality, val grams: Long)

/** What the last cast did, for the catch card: [itemId] is null when nothing bit. */
@Serializable
data class CastResult(
    val spot: FishingSpot,
    val itemId: String? = null,
    val grams: Long = 0,
    val quality: Quality = Quality.NORMAL,
)

/**
 * A player's fishing (CTL-701): the [license] and the [smallBangka] for the river (a fisher starts with both), crab
 * [traps] owned and [trapsSet] today, the crab [trapGrams] waiting in them, the [creel] of part kilos, [castsToday]
 * (each cast's rolls come from it), the end of a deep-sea trip ([atSeaUntil]) and the [lastCast].
 */
@Serializable
data class FishingGear(
    val license: Boolean = false,
    val smallBangka: Boolean = false,
    val traps: Int = 0,
    val trapsSet: Int = 0,
    val trapGrams: Long = 0,
    val creel: List<CreelEntry> = emptyList(),
    val castsToday: Int = 0,
    val atSeaUntil: Clock? = null,
    val lastCast: CastResult? = null,
)

/** True when [Player] holds a rod: a fisher's bamboo rod, or one bought ([Upgrade.ROD_2]). */
val Player.holdsRod: Boolean get() = Tool.ROD in tools

/** The chance a cast with [player]'s rod bites, in percent: the rod tier's, plus the bait's when [bait]. */
fun Tunables.biteChancePercent(player: Player, bait: Boolean): Int {
    val tiers = fishing.biteChanceByTier
    val tier = player.tool(Tool.ROD).tier.coerceIn(1, tiers.size)
    return tiers[tier - 1] + if (bait) fishing.baitBitePercent else 0
}

/** A cast with [player]'s rod: [FishingTunables.castCost], +20% stamina while the rod is worn (the tier saves none). */
fun Tunables.castCost(player: Player): Cost {
    val cost = fishing.castCost
    if (!worn(player.tool(Tool.ROD))) return cost
    return cost.copy(stamina = roundDiv(cost.stamina.toLong() * wornToolStaminaPercent, 100).toInt())
}

/** Why [player] can't cast at [spot] now, or null when the spot is open to them (rod and license aside). */
fun GameState.spotRefusal(player: Player, spot: FishingSpot): Rejection? {
    val rules = tunables.fishing.spots.getValue(spot)
    val minutes = tunables.castCost(player).minutes
    val ends = player.clock.minutes + minutes
    return when {
        player.level(Skill.FISHING) < rules.level -> Rejection.SkillTooLow(Skill.FISHING, rules.level)

        spot == FishingSpot.RIVER && !player.fishing.smallBangka -> Rejection.NoBangka

        spot == FishingSpot.COAST && TownProject.FISHING_PIER !in projects -> Rejection.SpotClosed(spot)

        spot == FishingSpot.DEEP_SEA -> player.fishing.atSeaUntil.let { until ->
            if (until == null || ends > until.minutes) Rejection.NotAtSea else null
        }

        player.clock < rules.opens || ends > rules.closes.minutes -> Rejection.SpotClosed(spot)

        else -> null
    }
}

/** Why [player] can't cast at [spot] now: no rod, no license, or [spotRefusal]. Null when they can (stamina aside). */
fun GameState.castRefusal(player: Player, spot: FishingSpot): Rejection? = when {
    !player.holdsRod -> Rejection.NoRod
    !player.fishing.license -> Rejection.NoFishingLicense
    else -> spotRefusal(player, spot)
}

/**
 * [Action.Cast] at [spot]: [castCost], the rod wears. It bites at [biteChancePercent]; a bite lands a fish from the
 * spot's table, its grams rolled in the row's range, at normal quality, or silver or gold (by Fishing level, as crops)
 * on a perfect [timing]. Kilos go to the bag whole ([FishingGear.creel] keeps the rest). XP: [XpAction.CATCH] on a
 * bite (+[FishingTunables.perfectBonusXp] when perfect), else [XpAction.CAST]. Every roll comes from the cast's own
 * stream ([castSeed]), so fishing never moves the weather or the events.
 */
internal fun GameState.cast(actor: String, spot: FishingSpot, timing: CastTiming, bait: Boolean): Outcome {
    val player = player(actor)
    val f = tunables.fishing
    val score = (timing as? CastTiming.Score)?.value
    if (score != null && score !in 0..100) return reject(Rejection.InvalidTiming(score))
    castRefusal(player, spot)?.let { return reject(it) }
    if (bait && player.inventory.count(ItemIds.BAIT) < 1) return reject(Rejection.NotEnoughGoods(ItemIds.BAIT, 0))
    val perfect = score != null && score >= f.perfectScore
    val random = SeededRandom(castSeed(actor, player.fishing.castsToday))
    val bite = random.nextDouble() * 100 < biteChancePercent(player, spot, bait)
    val result = if (bite) {
        val entry = pickCatch(player, spot, random)
        val grams = f.scaled(entry.minGrams + random.nextInt(0, (entry.maxGrams - entry.minGrams).toInt() + 1))
        val quality = if (perfect) tunables.perfectQuality(random, player.level(Skill.FISHING)) else Quality.NORMAL
        CastResult(spot, entry.itemId, grams, quality)
    } else {
        CastResult(spot)
    }
    return spend(tunables.castCost(player), actor) {
        val baited = if (bait) it.copy(inventory = it.inventory.take(ItemIds.BAIT, 1).first) else it
        val cast = baited.used(Tool.ROD, tunables).copy(
            fishing = baited.fishing.copy(castsToday = baited.fishing.castsToday + 1, lastCast = result),
        )
        val itemId = result.itemId
        when {
            itemId == null -> cast.gainXp(tunables, XpAction.CAST)

            else -> cast.landed(itemId, result.quality, result.grams, date).gainXp(tunables, XpAction.CATCH)
                .let { p -> if (perfect) p.gainBonusXp(tunables, Skill.FISHING, f.perfectBonusXp.toLong()) else p }
        }
    }
}

/**
 * The chance a cast at [spot] bites now (CTL-1026): [Tunables.biteChancePercent], less
 * [GrowingPainsTunables.pollutionBitePercent] points at the pond and the river while [polluted] (never below 0).
 */
fun GameState.biteChancePercent(player: Player, spot: FishingSpot, bait: Boolean): Int {
    val chance = tunables.biteChancePercent(player, bait)
    if (!pollutedWater(spot)) return chance
    return (chance - tunables.government.town.pains.pollutionBitePercent).coerceAtLeast(0)
}

/** True when [spot]'s water is dirty (CTL-1026): the pond or the river while [polluted]. */
fun GameState.pollutedWater(spot: FishingSpot): Boolean =
    (spot == FishingSpot.POND || spot == FishingSpot.RIVER) && polluted()

/**
 * The row a bite lands: by weight among the rows open to [player] at [spot] now, the fisher's perk on rare rows. In
 * polluted water ([pollutedWater], CTL-1026) a rare row weighs 0 (when every open row is rare, the first lands).
 */
internal fun GameState.pickCatch(player: Player, spot: FishingSpot, random: SeededRandom): CatchEntry {
    val level = player.level(Skill.FISHING)
    val open = tunables.fishing.spots.getValue(spot).catches.filter { entry ->
        level >= entry.fromLevel && (entry.nightFrom == null || player.clock >= entry.nightFrom)
    }
    val perk = if (player.role == Role.FISHER) tunables.fishing.rarePerkPercent else 0
    val set = if (player.setComplete(CollectionSet.FISH)) tunables.collection.fishRarePercent else 0
    val dirty = pollutedWater(spot)
    val weights = open.map { if (it.rare && dirty) 0 else it.weightPercent + if (it.rare) perk + set else 0 }
    if (weights.sum() <= 0) return open.first()
    var roll = random.nextDouble() * weights.sum()
    open.forEachIndexed { i, entry ->
        roll -= weights[i]
        if (roll < 0) return entry
    }
    return open.last()
}

/** [grams] rolled in a catch row's range, as landed: [FishingTunables.fishKgPercent] of them, rounded half up. */
internal fun FishingTunables.scaled(grams: Long): Long = roundDiv(grams * fishKgPercent, 100)

/** A perfect catch's quality at Fishing [level]: gold at the crops' gold chance for that level, else silver. */
private fun Tunables.perfectQuality(random: SeededRandom, level: Int): Quality =
    if (random.nextDouble() * 100 < qualityChances(level).second) Quality.GOLD else Quality.SILVER

/**
 * [grams] of [itemId] at [quality] caught on [on]: a fish counted in pieces goes to the bag as one; kilos join the
 * [FishingGear.creel] and its whole kilos move to the bag, the rest waits for the next fish of the kind. The bag's
 * kilos count in [Tally.fishKg] (a piece as its catalog weight).
 */
internal fun Player.landed(itemId: String, quality: Quality, grams: Long, on: GameDate): Player {
    val item = Catalog.item(itemId)
    if (item.unit == ItemUnit.PIECE) {
        return copy(inventory = inventory.add(itemId, 1, on, quality)).fishCounted(item.weightKg.roundToLong())
            .bookFound(itemId, quality, 1, on.day)
    }
    val held = fishing.creel.firstOrNull { it.itemId == itemId && it.quality == quality }?.grams ?: 0L
    val total = held + grams
    val kg = total / GRAMS_PER_KG
    val others = fishing.creel.filterNot { it.itemId == itemId && it.quality == quality }
    val creel = if (total % GRAMS_PER_KG > 0) others + CreelEntry(itemId, quality, total % GRAMS_PER_KG) else others
    val bag = if (kg > 0) inventory.add(itemId, kg, on, quality) else inventory
    return copy(inventory = bag, fishing = fishing.copy(creel = creel)).fishCounted(kg)
        .bookFound(itemId, quality, kg, on.day)
}

/** The night: what is left in the creel goes to the bag as whole kilos, rounded half up (part kilos never keep). */
internal fun Player.creelEmptied(on: GameDate): Player {
    if (fishing.creel.isEmpty()) return this
    val bag = fishing.creel.fold(inventory) { inv, entry ->
        val kg = roundDiv(entry.grams, GRAMS_PER_KG)
        if (kg > 0) inv.add(entry.itemId, kg, on, entry.quality) else inv
    }
    // The creel's kilos were found when they were caught: the entry exists, only its count grows (CTL-944).
    val booked = fishing.creel.fold(this) { p, entry ->
        val kg = roundDiv(entry.grams, GRAMS_PER_KG)
        if (kg > 0) p.bookFound(entry.itemId, entry.quality, kg, on.day) else p
    }
    return booked.copy(inventory = bag, fishing = fishing.copy(creel = emptyList()))
        .fishCounted(fishing.creel.sumOf { roundDiv(it.grams, GRAMS_PER_KG) })
}

/** [kg] of fish come into the bag: counted for the fisher's goal (CTL-708). */
private fun Player.fishCounted(kg: Long): Player =
    if (kg <= 0) this else copy(tally = tally.copy(fishKg = tally.fishKg + kg))

/** True while the river takes a trap visit ([FishingTunables.trapCost]) starting at [player]'s clock. */
private fun GameState.riverOpen(player: Player): Boolean {
    val rules = tunables.fishing.spots.getValue(FishingSpot.RIVER)
    return player.clock >= rules.opens &&
        player.clock.minutes + tunables.fishing.trapCost.minutes <= rules.closes.minutes
}

/**
 * Why [player] can't set or collect traps now: Fishing [FishingTunables.trapLevel], the license, the small bangka and
 * the river's hours.
 */
fun GameState.trapRefusal(player: Player): Rejection? {
    val f = tunables.fishing
    return when {
        player.level(Skill.FISHING) < f.trapLevel -> Rejection.SkillTooLow(Skill.FISHING, f.trapLevel)
        !player.fishing.license -> Rejection.NoFishingLicense
        !player.fishing.smallBangka -> Rejection.NoBangka
        !riverOpen(player) -> Rejection.SpotClosed(FishingSpot.RIVER)
        else -> null
    }
}

/** [Action.BuyTrap]: one crab trap at the Hardware Store, [FishingTunables.trapPrice] after inflation. */
internal fun GameState.buyTrap(actor: String): Outcome {
    val player = player(actor)
    val f = tunables.fishing
    val price = inflated(f.trapPrice)
    return when {
        !tunables.hardwareStoreOpen(player.clock) -> reject(Rejection.HardwareStoreClosed)

        player.level(Skill.FISHING) < f.trapLevel -> reject(Rejection.SkillTooLow(Skill.FISHING, f.trapLevel))

        player.fishing.traps >= f.maxTraps -> reject(Rejection.TrapLimit(f.maxTraps))

        player.cash < price -> reject(Rejection.NotEnoughCash(needed = price, available = player.cash))

        else -> spend(tunables.errandCost, actor) {
            it.copy(cash = it.cash - price, fishing = it.fishing.copy(traps = it.fishing.traps + 1))
                .flow(MoneyFlow.UPGRADES, -price)
        }
    }
}

/** [Action.SetTrap]: one trap owned and not yet set today goes into the river; it is rolled tonight. */
internal fun GameState.setTrap(actor: String): Outcome {
    val player = player(actor)
    trapRefusal(player)?.let { return reject(it) }
    if (player.fishing.trapsSet >= player.fishing.traps) return reject(Rejection.NoTrapToSet(player.fishing.traps))
    return spend(tunables.fishing.trapCost, actor) {
        it.copy(fishing = it.fishing.copy(trapsSet = it.fishing.trapsSet + 1))
    }
}

/** [Action.CollectTraps]: the crabs the traps caught overnight join the bag ([landed]). */
internal fun GameState.collectTraps(actor: String): Outcome {
    val player = player(actor)
    trapRefusal(player)?.let { return reject(it) }
    if (player.fishing.trapGrams <= 0) return reject(Rejection.NothingInTraps)
    return spend(tunables.fishing.trapCost, actor) {
        it.copy(fishing = it.fishing.copy(trapGrams = 0))
            .landed(ItemIds.CRAB, Quality.NORMAL, it.fishing.trapGrams, date)
    }
}

/**
 * The night's traps ([NightStep.OVERNIGHT_JOBS]): each trap set today holds a crab at [FishingTunables.trapCrabPercent],
 * its grams rolled from the traps' own stream (the world seed, the night and the player); they wait to be collected.
 */
internal fun GameState.trapsOvernight(player: Player): Player {
    val set = player.fishing.trapsSet
    if (set == 0) return player
    val f = tunables.fishing
    val random = SeededRandom(mix(mix(mix(worldSeed, TRAP_STREAM), date.day), playerSalt(player.id)))
    val grams = (1..set).sumOf {
        if (random.nextDouble() * 100 < f.trapCrabPercent) {
            f.scaled(f.trapCrabMinGrams + random.nextInt(0, (f.trapCrabMaxGrams - f.trapCrabMinGrams).toInt() + 1))
        } else {
            0L
        }
    }
    return player.copy(fishing = player.fishing.copy(trapsSet = 0, trapGrams = player.fishing.trapGrams + grams))
}

/**
 * [Action.DeepSeaTrip]: the motor bangka out ([FishingTunables.deepSeaTripPrice] after inflation,
 * [MoneyFlow.FARES]), boarding between the deep sea's opening and closing; the player is at sea, where
 * [FishingSpot.DEEP_SEA] casts are allowed, for [FishingTunables.deepSeaTripMinutes] from boarding.
 */
internal fun GameState.deepSeaTrip(actor: String): Outcome {
    val player = player(actor)
    val f = tunables.fishing
    val rules = f.spots.getValue(FishingSpot.DEEP_SEA)
    val price = inflated(f.deepSeaTripPrice)
    val back = player.clock.minutes + f.deepSeaTripMinutes
    return when {
        player.level(Skill.FISHING) < rules.level -> reject(Rejection.SkillTooLow(Skill.FISHING, rules.level))

        !player.fishing.license -> reject(Rejection.NoFishingLicense)

        player.clock < rules.opens || player.clock > rules.closes -> reject(Rejection.SpotClosed(FishingSpot.DEEP_SEA))

        back > Clock.DAY_LENGTH -> reject(Rejection.TooLate(back))

        player.fishing.atSeaUntil?.let { it > player.clock } == true -> reject(Rejection.AlreadyAtSea)

        player.cash < price -> reject(Rejection.NotEnoughCash(needed = price, available = player.cash))

        else -> spend(Cost(0, 0), actor) {
            it.copy(cash = it.cash - price, fishing = it.fishing.copy(atSeaUntil = Clock(back)))
                .flow(MoneyFlow.FARES, -price)
        }
    }
}

/** [Action.BuyBait]: [count] pieces of bait at the cooperative, [FishingTunables.baitPrice] each after inflation. */
internal fun GameState.buyBait(actor: String, count: Long): Outcome {
    val player = player(actor)
    val price = inflated(tunables.fishing.baitPrice) * count
    return when {
        count <= 0 -> reject(Rejection.InvalidQuantity(count))

        !tunables.cooperativeOpen(player.clock) -> reject(Rejection.CooperativeClosed)

        player.cash < price -> reject(Rejection.NotEnoughCash(needed = price, available = player.cash))

        else -> spend(tunables.errandCost, actor) {
            it.copy(cash = it.cash - price, inventory = it.inventory.add(ItemIds.BAIT, count, date))
                .flow(MoneyFlow.FEED_AND_SEED, -price)
        }
    }
}

/** A town project finished: its flag is set for good ([GameState.projects]). */
fun GameState.build(project: TownProject): GameState = copy(projects = projects + project)

/** The seed of [actor]'s [cast]-th cast today: the world seed, the day and the player only, never the game's stream. */
private fun GameState.castSeed(actor: String, cast: Int): Int =
    mix(mix(mix(mix(worldSeed, CAST_STREAM), date.day), playerSalt(actor)), cast)

private fun playerSalt(id: String): Int = id.fold(PLAYER_SALT) { h, c -> h * 31 + c.code }

private const val GRAMS_PER_KG = 1_000L

/** Salts for fishing's own streams. */
private const val CAST_STREAM = 0x0F15_CA57
private const val TRAP_STREAM = 0x0C2A_B7A9
private const val PLAYER_SALT = 0x0F15_4E25
