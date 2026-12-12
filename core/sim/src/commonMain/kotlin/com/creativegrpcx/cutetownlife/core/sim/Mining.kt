package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.Season
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import kotlin.math.floor
import kotlinx.serialization.Serializable

/** How dangerous cave-ins are (Design Review M12), a host setting: offline worlds play [MILD]. */
@Serializable
enum class MiningDanger {
    /** A warning, and Keep swinging can injure. */
    REAL,

    /** Warnings only: nothing injures. */
    MILD,

    /** No cave-ins at all. */
    OFF,
}

/** One find a swing can turn up: [itemId] at [weight] among its list, [min]..[max] units of it. */
@Serializable
data class MiningFind(val itemId: String, val weight: Int, val min: Long = 1, val max: Long = 1)

/** The finds of the cave floors from [fromFloor] down to the next band's first floor (Design Review M13). */
@Serializable
data class FloorBand(val fromFloor: Int, val finds: List<MiningFind>)

/**
 * Mining's numbers ([Tunables.mining], Design Reviews F2, M12, M13). The quarry pass costs [passPrice]; the trip there
 * or back is [tripMinutes] and [tripFare] (walking: [walkMinutes], free). The open quarry has [nodesPerDay] nodes a
 * player a day, each one [swingCost] swing for one of [nodeFinds]. The cave has [floors] floors of [minRocks]..
 * [maxRocks] rocks, each with its band's finds ([floorBands]) and a [ladderPercent] chance to show the ladder down; an
 * elevator every [elevatorEvery] floors; a swing costs 1 stamina more per [extraStaminaEvery] floors. Entering,
 * taking the ladder and leaving are [caveMoveCost]; shoring up is [shoreUpCost].
 *
 * Cave-ins (M12): a swing rolls [caveInBasisPoints] + [caveInPerTenFloorsBasisPoints] per 10 floors (in hundredths
 * of a percent), × the season's [caveInSeasonPercent], × [hardHatPercent] with a hard hat. Under [danger] REAL, Keep
 * swinging injures at [keepSwingingInjuryPercent]: carried out at [injuredStamina] stamina, up to
 * [injuredDropMaxPercent] of the trip's finds dropped.
 *
 * Carrying: [carryKg] a trip ([backpackKg] more with a backpack), the rest by mine cart to quarry storage; delivery
 * [deliveryPrice] per started [deliveryKg] kg. Selling: the Hardware Store buys [hardwareBuys], the junkshop
 * ([junkshopOpens]..[junkshopCloses]) [junkshopBuys], both at the wholesale formula at normal stock; the Village Fund
 * buys at [fundPricePerKg] and starts with [villageFundStart]. Smelting ([blacksmithOpens]..[blacksmithCloses]):
 * [smeltOre] ore + [smeltCoalKg] kg coal + [smeltPrice] → one of [bars] overnight.
 *
 * Every find, a node's or a rock's, is [mineKgPercent] of the units rolled (CTL-704: one drop multiplier, back-solved
 * so mining pays 60–90% of the median core role an active hour; CTL-838 re-solved it to 1,564 after CTL-803's
 * buyers); a part unit is one more at its share of a roll. A rock from floor [DEEP_FIND_FLOOR] (11) down finds
 * [deepFindPercent] of that again ([findPercent], CTL-839: the deep floors' iron and silver had miners earning 3–4×
 * everyone; 100 is no change). CTL-839 solved the pair: [deepFindPercent] 38 for No runaway ≈ 2.5× in the
 * miner-worker scenario, then [mineKgPercent] 2,150 for the miner-farmer's Mining pays (73%), both scenarios at 2.5×.
 * The backpack
 * (CTL-804, Hardware Store) costs [backpackPrice] (the doc's band is ₱300–2,000).
 *
 * The deep cave (CTL-962): [floors] 40, floors 21–30 and 31–40 with their own bands (gold ore, jade, ruby, fossils);
 * floor 40 is the bottom. [wholeFinds] (the fossils) are always the units rolled (1), never scaled by [findPercent].
 * The miner brain goes no deeper than [brainMaxFloor] (20; a what-if lever, the brains' play unchanged).
 */
@Serializable
data class MiningTunables(
    val passPrice: Long = 1_000,
    val tripMinutes: Int = 40,
    val tripFare: Long = 25,
    val walkMinutes: Int = 60,
    val nodesPerDay: Int = 10,
    val swingCost: Cost = Cost(minutes = 5, stamina = 8),
    val nodeFinds: List<MiningFind> = listOf(
        MiningFind(ItemIds.STONE, 50, 3, 6),
        MiningFind(ItemIds.GRAVEL, 30, 3, 6),
        MiningFind(ItemIds.CLAY, 20, 3, 6),
    ),
    val floors: Int = 40,
    val minRocks: Int = 8,
    val maxRocks: Int = 12,
    val ladderPercent: Int = 15,
    val elevatorEvery: Int = 5,
    val extraStaminaEvery: Int = 10,
    val caveMoveCost: Cost = Cost(minutes = 5, stamina = 0),
    val shoreUpCost: Cost = Cost(minutes = 10, stamina = 3),
    // M13's bands; each find's share and amount are the dev's numbers (CTL-703), back-solved in CTL-704.
    val floorBands: List<FloorBand> = listOf(
        FloorBand(
            1,
            listOf(
                MiningFind(ItemIds.STONE, 50, 2, 4),
                MiningFind(ItemIds.COAL, 30, 1, 2),
                MiningFind(ItemIds.COPPER_ORE, 20),
            ),
        ),
        FloorBand(11, listOf(MiningFind(ItemIds.IRON_ORE, 70), MiningFind(ItemIds.QUARTZ, 30))),
        FloorBand(
            15,
            listOf(
                MiningFind(ItemIds.IRON_ORE, 55),
                MiningFind(ItemIds.SILVER_ORE, 35),
                MiningFind(ItemIds.AMETHYST, 10),
            ),
        ),
        // CTL-962 (DECISIONS 2026-12-10): the deep cave, floors 21–40 (M13: jade, gold, ruby and rare fossils).
        FloorBand(
            21,
            listOf(
                MiningFind(ItemIds.IRON_ORE, 25),
                MiningFind(ItemIds.SILVER_ORE, 40),
                MiningFind(ItemIds.GOLD_ORE, 15),
                MiningFind(ItemIds.AMETHYST, 12),
                MiningFind(ItemIds.JADE, 8),
            ),
        ),
        FloorBand(
            31,
            listOf(
                MiningFind(ItemIds.SILVER_ORE, 30),
                MiningFind(ItemIds.GOLD_ORE, 30),
                MiningFind(ItemIds.JADE, 20),
                MiningFind(ItemIds.RUBY, 10),
                MiningFind(ItemIds.SHELL_FOSSIL, 6),
                MiningFind(ItemIds.FERN_FOSSIL, 4),
            ),
        ),
    ),
    val caveInBasisPoints: Int = 50,
    val caveInPerTenFloorsBasisPoints: Int = 10,
    val caveInSeasonPercent: Map<Season, Int> = mapOf(Season.RAINY to 150, Season.TYPHOON to 150),
    val hardHatPercent: Int = 50,
    val danger: MiningDanger = MiningDanger.MILD,
    val keepSwingingInjuryPercent: Int = 50,
    val injuredStamina: Int = 20,
    val injuredDropMaxPercent: Int = 30,
    val carryKg: Int = 20,
    val backpackKg: Int = 10,
    val deliveryPrice: Long = 20,
    val deliveryKg: Int = 50,
    val hardwareBuys: List<String> = listOf(
        ItemIds.STONE,
        ItemIds.GRAVEL,
        ItemIds.CLAY,
        ItemIds.COPPER_BAR,
        ItemIds.IRON_BAR,
        ItemIds.SILVER_BAR,
    ),
    val junkshopBuys: List<String> = listOf(
        ItemIds.COPPER_ORE,
        ItemIds.IRON_ORE,
        ItemIds.SILVER_ORE,
        ItemIds.QUARTZ,
        ItemIds.AMETHYST,
        ItemIds.GOLD_BAR,
        ItemIds.RUBY,
        ItemIds.GOLD_ORE,
        ItemIds.JADE,
        ItemIds.SHELL_FOSSIL,
        ItemIds.FERN_FOSSIL,
    ),
    val junkshopReducedGoods: List<String> = listOf(
        ItemIds.SILVER_ORE,
        ItemIds.QUARTZ,
        ItemIds.AMETHYST,
        ItemIds.GOLD_BAR,
        ItemIds.RUBY,
        ItemIds.GOLD_ORE,
        ItemIds.JADE,
        ItemIds.SHELL_FOSSIL,
        ItemIds.FERN_FOSSIL,
    ),
    val junkshopPricePercent: Int = 60,
    val junkshopOpens: Clock = Clock.at(8, 0),
    val junkshopCloses: Clock = Clock.at(17, 0),
    val fundPricePerKg: Map<String, Long> = mapOf(ItemIds.STONE to 5, ItemIds.GRAVEL to 4),
    val villageFundStart: Long = 5_000,
    val blacksmithOpens: Clock = Clock.at(8, 0),
    val blacksmithCloses: Clock = Clock.at(17, 0),
    val smeltOre: Long = 4,
    val smeltCoalKg: Long = 1,
    val smeltPrice: Long = 30,
    val bars: Map<String, String> = mapOf(
        ItemIds.COPPER_ORE to ItemIds.COPPER_BAR,
        ItemIds.IRON_ORE to ItemIds.IRON_BAR,
        ItemIds.SILVER_ORE to ItemIds.SILVER_BAR,
        ItemIds.GOLD_ORE to ItemIds.GOLD_BAR,
    ),
    val mineKgPercent: Int = 2_150,
    val backpackPrice: Long = 800,
    val deepFindPercent: Int = 38,
    val wholeFinds: List<String> = listOf(ItemIds.SHELL_FOSSIL, ItemIds.FERN_FOSSIL),
    val brainMaxFloor: Int = 20,
)

/** The first cave floor whose rocks find [MiningTunables.deepFindPercent] more (CTL-839): floors 11 and below. */
const val DEEP_FIND_FLOOR: Int = 11

/**
 * The share of the units rolled that a swing on [floor] (0: the open quarry) finds, in percent: [mineKgPercent], and
 * from [DEEP_FIND_FLOOR] down [deepFindPercent] of it (CTL-839).
 */
fun MiningTunables.findPercent(floor: Int): Int =
    if (floor >= DEEP_FIND_FLOOR) mineKgPercent * deepFindPercent / 100 else mineKgPercent

/** The safety gear the Hardware Store sells for the cave, at its catalog price; a hard hat and a lamp are kept. */
val MINING_GEAR: List<String> = listOf(ItemIds.SUPPORT_BEAM, ItemIds.HARD_HAT, ItemIds.LAMP)

/** One rock of a cave floor: what breaking it finds ([itemId], [units]) and whether the ladder down is under it. */
@Serializable
data class CaveRock(val itemId: String, val units: Long, val ladder: Boolean)

/**
 * A player's mining (CTL-703): the quarry [pass], the deepest [elevator] floor reached (0: none), where they are
 * ([atQuarry], and on cave [floor] when not null), the open quarry's [nodesToday], [swingsToday] (each swing's rolls
 * come from it), the rocks broken per floor today ([rocksBroken]), floors shored up today ([shored]), a pending
 * cave-in [warning], [injured] until the next morning or a healer, the [trip]'s finds carried, the [storage] at the
 * quarry, a [backpack], the bars [smelting] tonight, and the kg a trip by vehicle carries ([tripCargoKg], CTL-1002;
 * null: on foot or by jeep). [minedGramsToday] (CTL-1026): what every find today weighed, carried or stored; the night
 * logs it for pollution ([GameState.minedKg]) and the quarry quota reads it.
 */
@Serializable
data class MiningGear(
    val pass: Boolean = false,
    val elevator: Int = 0,
    val atQuarry: Boolean = false,
    val floor: Int? = null,
    val nodesToday: Int = 0,
    val swingsToday: Int = 0,
    val rocksBroken: Map<Int, Int> = emptyMap(),
    val shored: Set<Int> = emptySet(),
    val warning: Boolean = false,
    val injured: Boolean = false,
    val trip: Map<String, Long> = emptyMap(),
    val storage: Map<String, Long> = emptyMap(),
    val backpack: Boolean = false,
    val smelting: Map<String, Long> = emptyMap(),
    val tripCargoKg: Int? = null,
    val minedGramsToday: Long = 0,
)

/** True while [MiningGear.warning] holds the player: only Step back, Shore up or Keep swinging go through. */
internal fun Action.answersCaveIn(): Boolean =
    this is Action.StepBack || this is Action.ShoreUp || this is Action.KeepSwinging || this is Action.Pay

/** The floor [floor] of the cave for [playerId] today: the same seed, day and player give the same rocks. */
fun GameState.caveFloor(playerId: String, floor: Int): List<CaveRock> {
    val m = tunables.mining
    val random = SeededRandom(mix(mix(mix(mix(worldSeed, FLOOR_STREAM), date.day), minerSalt(playerId)), floor))
    val finds = m.floorBands.last { it.fromFloor <= floor }.finds
    return List(random.nextInt(m.minRocks, m.maxRocks + 1)) {
        val find = pick(finds, random)
        val rolled = roll(find, random)
        // CTL-962: a fossil is one whole find, never scaled up.
        val units = if (find.itemId in m.wholeFinds) rolled else m.scaled(rolled, random, m.findPercent(floor))
        CaveRock(find.itemId, units, ladder = random.nextInt(0, 100) < m.ladderPercent)
    }
}

/** The cave-in chance of a swing on [floor] for [player] today, in hundredths of a percent (0 with danger OFF). */
fun GameState.caveInBasisPoints(player: Player, floor: Int): Int {
    val m = tunables.mining
    if (m.danger == MiningDanger.OFF) return 0
    val base = m.caveInBasisPoints + m.caveInPerTenFloorsBasisPoints * (floor / 10)
    val season = base * (m.caveInSeasonPercent[date.season] ?: 100) / 100
    return if (player.inventory.count(ItemIds.HARD_HAT) > 0) season * m.hardHatPercent / 100 else season
}

/** A swing on [floor] (0: the open quarry): [MiningTunables.swingCost], 1 stamina more per 10 floors. */
fun Tunables.swingCost(floor: Int): Cost =
    mining.swingCost.copy(stamina = mining.swingCost.stamina + floor / mining.extraStaminaEvery)

/**
 * What [player] can carry this trip, in grams: [MiningTunables.carryKg], more with a backpack; a trip that came by
 * vehicle ([MiningGear.tripCargoKg], CTL-1002) carries the higher of the two.
 */
fun Tunables.carryGrams(player: Player): Long {
    val onFoot = mining.carryKg + if (player.mining.backpack) mining.backpackKg else 0
    return maxOf(onFoot, player.mining.tripCargoKg ?: 0) * GRAMS_PER_KG
}

/** The grams of the finds [player] carries this trip ([MiningGear.trip]). */
val Player.carriedGrams: Long get() = mining.trip.entries.sumOf { (id, units) -> units * unitGrams(id) }

/** [Action.BuyQuarryPass] at the village hall: [MiningTunables.passPrice] after inflation, [MoneyFlow.PERMITS]. */
internal fun GameState.buyQuarryPass(actor: String): Outcome {
    val player = player(actor)
    val price = quarryPassPrice()
    return when {
        player.mining.pass -> reject(Rejection.AlreadyHasQuarryPass)

        player.cash < price -> reject(Rejection.NotEnoughCash(needed = price, available = player.cash))

        else -> spend(tunables.errandCost, actor) {
            it.copy(cash = it.cash - price, mining = it.mining.copy(pass = true)).flow(MoneyFlow.PERMITS, -price)
        }
    }
}

/** [Action.BuyBackpack] at the Hardware Store: [MiningTunables.backpackPrice] after inflation, [MoneyFlow.UPGRADES]. */
internal fun GameState.buyBackpack(actor: String): Outcome {
    val player = player(actor)
    val price = inflated(tunables.mining.backpackPrice)
    return when {
        !tunables.hardwareStoreOpen(player.clock) -> reject(Rejection.HardwareStoreClosed)

        player.mining.backpack -> reject(Rejection.AlreadyHasBackpack)

        player.cash < price -> reject(Rejection.NotEnoughCash(needed = price, available = player.cash))

        else -> spend(tunables.errandCost, actor) {
            it.copy(cash = it.cash - price, mining = it.mining.copy(backpack = true)).flow(MoneyFlow.UPGRADES, -price)
        }
    }
}

/**
 * [Action.GoToQuarry]: the jeep there ([MiningTunables.tripMinutes], [MiningTunables.tripFare], [MoneyFlow.FARES]) or
 * on foot ([MiningTunables.walkMinutes]); it needs the quarry road and the pass. A new trip carries nothing yet.
 * [by] a vehicle (CTL-1001, CTL-1002): free, its row's [VehicleSpec.quarryMinutes] (walking pace when worn), today
 * marked ridden, and the trip carries its [VehicleSpec.cargoKg] when that is more ([carryGrams]); [Rejection.NoVehicle]
 * without that kind. [by] wins over [walk].
 */
internal fun GameState.goToQuarry(actor: String, walk: Boolean, by: VehicleKind? = null): Outcome {
    val player = player(actor)
    val m = tunables.mining
    val fare = if (walk || by != null) 0L else inflated(m.tripFare)
    val (byMinutes, noVehicle) = if (by != null) tripBy(player, by) else (0 to null)
    return when {
        TownProject.QUARRY_ROAD !in projects -> reject(Rejection.QuarryClosed)

        !player.mining.pass -> reject(Rejection.NoQuarryPass)

        player.mining.injured -> reject(Rejection.Injured)

        player.mining.atQuarry -> reject(Rejection.AlreadyAtQuarry)

        noVehicle != null -> reject(noVehicle)

        player.cash < fare -> reject(Rejection.NotEnoughCash(needed = fare, available = player.cash))

        else -> spend(Cost(tripMinutes(walk, by, byMinutes), 0), actor) {
            val cargo = by?.let { kind -> tunables.tripCargoKg(kind) }
            val arrived = it.copy(
                cash = it.cash - fare,
                mining = it.mining.copy(atQuarry = true, trip = emptyMap(), tripCargoKg = cargo),
            )
            (if (by != null) arrived.markedRidden(by, date.day) else arrived).flow(MoneyFlow.FARES, -fare)
        }
    }
}

/** A quarry trip's minutes: by vehicle [byMinutes], else on foot or by jeep. */
private fun GameState.tripMinutes(walk: Boolean, by: VehicleKind?, byMinutes: Int): Int = when {
    by != null -> byMinutes
    walk -> tunables.mining.walkMinutes
    else -> tunables.mining.tripMinutes
}

/** [Action.LeaveQuarry]: back to the village as [goToQuarry] came, out of the cave first; the trip is over. */
internal fun GameState.leaveQuarry(actor: String, walk: Boolean, by: VehicleKind? = null): Outcome {
    val player = player(actor)
    val m = tunables.mining
    val fare = if (walk || by != null) 0L else inflated(m.tripFare)
    val (byMinutes, noVehicle) = if (by != null) tripBy(player, by) else (0 to null)
    return when {
        !player.mining.atQuarry -> reject(Rejection.NotAtQuarry)

        noVehicle != null -> reject(noVehicle)

        player.cash < fare -> reject(Rejection.NotEnoughCash(needed = fare, available = player.cash))

        else -> spend(Cost(tripMinutes(walk, by, byMinutes), 0), actor) {
            val left = it.copy(
                cash = it.cash - fare,
                mining = it.mining.copy(atQuarry = false, floor = null, trip = emptyMap(), tripCargoKg = null),
            )
            (if (by != null) left.markedRidden(by, date.day) else left).flow(MoneyFlow.FARES, -fare)
        }
    }
}

/** Why [player] can't swing at the quarry or in the cave now (stamina and hours aside), or null. */
private fun miningRefusal(player: Player): Rejection? = when {
    player.mining.injured -> Rejection.Injured
    !player.mining.atQuarry -> Rejection.NotAtQuarry
    else -> null
}

/** [Action.MineNode]: one of today's open-quarry nodes, one swing, 3–6 kg of stone, gravel or clay. */
internal fun GameState.mineNode(actor: String): Outcome {
    val player = player(actor)
    val m = tunables.mining
    miningRefusal(player)?.let { return reject(it) }
    if (player.mining.floor != null) return reject(Rejection.InCave)
    if (player.mining.nodesToday >= m.nodesPerDay) return reject(Rejection.NoNodesLeft(m.nodesPerDay))
    quotaRefusal(player)?.let { return reject(it) }
    val random = SeededRandom(swingSeed(actor, player.mining.swingsToday))
    val find = pick(m.nodeFinds, random)
    val units = m.scaled(roll(find, random), random)
    return spend(tunables.swingCost(0), actor) {
        it.copy(mining = it.mining.copy(nodesToday = it.mining.nodesToday + 1, swingsToday = it.mining.swingsToday + 1))
            .found(find.itemId, units, this)
            .gainXp(tunables, XpAction.MINE)
    }
}

/**
 * [Action.EnterCave] at [floor]: floor 1, or an elevator floor reached before ([MiningGear.elevator]); the cave is
 * closed while a typhoon or super typhoon is over the village.
 */
internal fun GameState.enterCave(actor: String, floor: Int): Outcome {
    val player = player(actor)
    val m = tunables.mining
    miningRefusal(player)?.let { return reject(it) }
    return when {
        player.mining.floor != null -> reject(Rejection.InCave)

        stormToday?.strength.let { it == StormStrength.TYPHOON || it == StormStrength.SUPER_TYPHOON } ->
            reject(Rejection.CaveClosed)

        floor != 1 && (floor % m.elevatorEvery != 0 || floor > player.mining.elevator) ->
            reject(Rejection.NoElevator(floor))

        else -> spend(m.caveMoveCost, actor) { it.copy(mining = it.mining.copy(floor = floor)) }
    }
}

/**
 * [Action.MineRock]: the floor's next rock ([caveFloor]). Its swing rolls a cave-in ([caveInBasisPoints], none on a
 * floor shored up today): the warning comes with the swing, or before it with a lamp, when the swing isn't made.
 */
internal fun GameState.mineRock(actor: String): Outcome {
    val player = player(actor)
    val floor = player.mining.floor ?: return reject(miningRefusal(player) ?: Rejection.NotInCave)
    miningRefusal(player)?.let { return reject(it) }
    val broken = player.mining.rocksBroken[floor] ?: 0
    val rocks = caveFloor(actor, floor)
    if (broken >= rocks.size) return reject(Rejection.NoRocksLeft)
    quotaRefusal(player)?.let { return reject(it) }
    val random = SeededRandom(swingSeed(actor, player.mining.swingsToday))
    val caveIn = floor !in player.mining.shored && random.nextInt(0, 10_000) < caveInBasisPoints(player, floor)
    if (caveIn && player.inventory.count(ItemIds.LAMP) > 0) {
        // The lamp warns a swing earlier: the warning comes before this swing, which isn't made.
        return Outcome(
            updatePlayer(actor) {
                it.copy(mining = it.mining.copy(warning = true, swingsToday = it.mining.swingsToday + 1))
            },
        )
    }
    return spend(tunables.swingCost(floor), actor) { it.brokeRock(floor, rocks[broken], this).withWarning(caveIn) }
}

/**
 * [Action.KeepSwinging] through a warning: the next rock as [mineRock] (no new roll), then, with danger REAL, an
 * injury at [MiningTunables.keepSwingingInjuryPercent] ([injured]). MILD and OFF never injure.
 */
internal fun GameState.keepSwinging(actor: String): Outcome {
    val player = player(actor)
    if (!player.mining.warning) return reject(Rejection.NoCaveInWarning)
    val floor = player.mining.floor ?: return reject(Rejection.NotInCave)
    val broken = player.mining.rocksBroken[floor] ?: 0
    val rocks = caveFloor(actor, floor)
    if (broken >= rocks.size) return reject(Rejection.NoRocksLeft)
    quotaRefusal(player)?.let { return reject(it) }
    val m = tunables.mining
    val random = SeededRandom(swingSeed(actor, player.mining.swingsToday))
    val hurt = m.danger == MiningDanger.REAL && random.nextInt(0, 100) < m.keepSwingingInjuryPercent
    return spend(tunables.swingCost(floor), actor) { p ->
        val swung = p.brokeRock(floor, rocks[broken], this).withWarning(false)
        if (hurt) swung.injured(m, random) else swung
    }
}

/** [Action.StepBack] from a warning: out of the cave to the quarry, nothing lost; the clock waited. */
internal fun GameState.stepBack(actor: String): Outcome {
    if (!player(actor).mining.warning) return reject(Rejection.NoCaveInWarning)
    return Outcome(updatePlayer(actor) { it.copy(mining = it.mining.copy(warning = false, floor = null)) })
}

/** [Action.ShoreUp] a warning: a support beam from the bag makes this floor safe for the day. */
internal fun GameState.shoreUp(actor: String): Outcome {
    val player = player(actor)
    if (!player.mining.warning) return reject(Rejection.NoCaveInWarning)
    val floor = player.mining.floor ?: return reject(Rejection.NotInCave)
    val beams = player.inventory.count(ItemIds.SUPPORT_BEAM)
    if (beams < 1) return reject(Rejection.NotEnoughGoods(ItemIds.SUPPORT_BEAM, beams))
    return spend(tunables.mining.shoreUpCost, actor) {
        it.copy(
            inventory = it.inventory.take(ItemIds.SUPPORT_BEAM, 1).first,
            mining = it.mining.copy(warning = false, shored = it.mining.shored + floor),
        )
    }
}

/** [Action.DescendLadder]: once a rock broken on this floor showed the ladder; an elevator floor is kept. */
internal fun GameState.descendLadder(actor: String): Outcome {
    val player = player(actor)
    val m = tunables.mining
    val floor = player.mining.floor ?: return reject(Rejection.NotInCave)
    val broken = player.mining.rocksBroken[floor] ?: 0
    return when {
        floor >= m.floors -> reject(Rejection.DeepestFloor(m.floors))

        caveFloor(actor, floor).take(broken).none { it.ladder } -> reject(Rejection.NoLadder)

        else -> spend(m.caveMoveCost, actor) {
            val next = floor + 1
            val elevator = if (next % m.elevatorEvery == 0) maxOf(it.mining.elevator, next) else it.mining.elevator
            it.copy(mining = it.mining.copy(floor = next, elevator = elevator))
        }
    }
}

/** [Action.LeaveCave]: back up to the quarry. */
internal fun GameState.leaveCave(actor: String): Outcome {
    if (player(actor).mining.floor == null) return reject(Rejection.NotInCave)
    return spend(tunables.mining.caveMoveCost, actor) { it.copy(mining = it.mining.copy(floor = null)) }
}

/** [Action.CollectQuarryStorage]: at the quarry, what fits in this trip's carry comes out of the mine cart's storage. */
internal fun GameState.collectQuarryStorage(actor: String): Outcome {
    val player = player(actor)
    if (!player.mining.atQuarry) return reject(Rejection.NotAtQuarry)
    if (player.mining.storage.isEmpty()) return reject(Rejection.StorageEmpty)
    if (player.mining.storage.keys.none { unitGrams(it) <= tunables.carryGrams(player) - player.carriedGrams }) {
        return reject(Rejection.CarryFull)
    }
    return spend(tunables.errandCost, actor) { p ->
        p.mining.storage.entries.fold(p) { acc, (itemId, units) ->
            val fits = minOf(units, (tunables.carryGrams(acc) - acc.carriedGrams) / unitGrams(itemId))
            if (fits <= 0) return@fold acc
            val left = units - fits
            acc.carried(itemId, fits, this).copy(
                mining = acc.mining.copy(
                    trip = acc.mining.trip + (itemId to (acc.mining.trip[itemId] ?: 0) + fits),
                    storage = if (left > 0) acc.mining.storage + (itemId to left) else acc.mining.storage - itemId,
                ),
            )
        }
    }
}

/** What delivering [player]'s quarry storage costs: [MiningTunables.deliveryPrice] per started 50 kg, inflated. */
fun GameState.deliveryPrice(player: Player): Long {
    val m = tunables.mining
    val grams = player.mining.storage.entries.sumOf { (id, units) -> units * unitGrams(id) }
    val loads = (grams + m.deliveryKg * GRAMS_PER_KG - 1) / (m.deliveryKg * GRAMS_PER_KG)
    return inflated(m.deliveryPrice) * loads
}

/** [Action.DeliverQuarryStorage]: everything in quarry storage to the bag, [deliveryPrice] ([MoneyFlow.FARES]). */
internal fun GameState.deliverQuarryStorage(actor: String): Outcome {
    val player = player(actor)
    if (player.mining.storage.isEmpty()) return reject(Rejection.StorageEmpty)
    val price = deliveryPrice(player)
    if (player.cash < price) return reject(Rejection.NotEnoughCash(needed = price, available = player.cash))
    return spend(tunables.errandCost, actor) { p ->
        p.mining.storage.entries.fold(p) { acc, (itemId, units) -> acc.carried(itemId, units, this) }
            .copy(cash = p.cash - price, mining = p.mining.copy(storage = emptyMap()))
            .flow(MoneyFlow.FARES, -price)
    }
}

/**
 * What the Hardware Store or the junkshop pays for one unit of [itemId]: the wholesale formula at normal stock
 * ([MiningTunables.junkshopPricePercent] of it for [MiningTunables.junkshopReducedGoods]).
 */
fun Tunables.shopPrice(itemId: String): Double {
    val wholesale = Pricing.wholesaleSell(Catalog.item(itemId).basePrice, 1.0, 1.0, wholesaleSellDiscountPercent)
    // CTL-803: silver ore and gems fetch only junkshopPricePercent of it until the jeweler opens.
    return if (itemId in mining.junkshopReducedGoods) wholesale * mining.junkshopPricePercent / 100.0 else wholesale
}

/** True while the junkshop takes an [Tunables.errandCost]-long visit starting at [clock]. */
fun Tunables.junkshopOpen(clock: Clock): Boolean =
    clock >= mining.junkshopOpens && clock.minutes + errandCost.minutes <= mining.junkshopCloses.minutes

/** True while the blacksmith takes an [Tunables.errandCost]-long visit starting at [clock]. */
fun Tunables.blacksmithOpen(clock: Clock): Boolean =
    clock >= mining.blacksmithOpens && clock.minutes + errandCost.minutes <= mining.blacksmithCloses.minutes

/** A mined-goods shop: who buys what ([MiningTunables.hardwareBuys], [MiningTunables.junkshopBuys]). */
internal enum class MinedShop { HARDWARE, JUNKSHOP }

/** [Action.SellToHardware] / [Action.SellToJunkshop]: [quantity] of [itemId] at [shopPrice], [MoneyFlow.SHOP_SALES]. */
internal fun GameState.sellMined(actor: String, shop: MinedShop, itemId: String, quantity: Long): Outcome {
    val player = player(actor)
    val m = tunables.mining
    val (open, buys) = when (shop) {
        MinedShop.HARDWARE -> tunables.hardwareStoreOpen(player.clock) to m.hardwareBuys
        MinedShop.JUNKSHOP -> tunables.junkshopOpen(player.clock) to m.junkshopBuys
    }
    val held = player.inventory.count(itemId)
    return when {
        !open -> reject(if (shop == MinedShop.HARDWARE) Rejection.HardwareStoreClosed else Rejection.JunkshopClosed)

        itemId !in buys -> reject(Rejection.NotTraded(itemId))

        quantity <= 0 -> reject(Rejection.InvalidQuantity(quantity))

        held < quantity -> reject(Rejection.NotEnoughGoods(itemId, held))

        else -> {
            val paid = floor(tunables.shopPrice(itemId) * quantity + 0.5).toLong()
            spend(tunables.errandCost, actor) {
                it.copy(inventory = it.inventory.take(itemId, quantity).first).earn(paid)
                    .flow(MoneyFlow.SHOP_SALES, paid)
            }
        }
    }
}

/**
 * [Action.SellToFund]: [kg] of stone or gravel to the Village Fund at [MiningTunables.fundPricePerKg] for its projects,
 * paid out of [GameState.villageFund] ([MoneyFlow.FUND_SALES]); refused when the fund can't pay.
 */
internal fun GameState.sellToFund(actor: String, itemId: String, kg: Long): Outcome {
    val player = player(actor)
    val perKg = tunables.mining.fundPricePerKg[itemId] ?: return reject(Rejection.NotTraded(itemId))
    val held = player.inventory.count(itemId)
    val paid = perKg * kg
    return when {
        kg <= 0 -> reject(Rejection.InvalidQuantity(kg))

        held < kg -> reject(Rejection.NotEnoughGoods(itemId, held))

        villageFund < paid -> reject(Rejection.FundCantPay(needed = paid, available = villageFund))

        else -> spend(tunables.errandCost, actor) {
            it.copy(inventory = it.inventory.take(itemId, kg).first).earn(paid).flow(MoneyFlow.FUND_SALES, paid)
        }.let { out ->
            if (out.accepted) out.copy(state = out.state.fundMoved(FundLine.STONE_AND_GRAVEL, paid, actor)) else out
        }
    }
}

/**
 * [Action.Smelt] at the blacksmith: [bars] bars of [oreId], each [MiningTunables.smeltOre] ore, [MiningTunables.smeltCoalKg]
 * kg coal and [MiningTunables.smeltPrice] after inflation ([MoneyFlow.SMELTING]); they are ready the next morning.
 */
internal fun GameState.smelt(actor: String, oreId: String, bars: Long): Outcome {
    val player = player(actor)
    val m = tunables.mining
    val bar = m.bars[oreId] ?: return reject(Rejection.NotTraded(oreId))
    val ore = m.smeltOre * bars
    val coal = m.smeltCoalKg * bars
    val price = inflated(m.smeltPrice) * bars
    return when {
        !tunables.blacksmithOpen(player.clock) -> reject(Rejection.BlacksmithClosed)

        bars <= 0 -> reject(Rejection.InvalidQuantity(bars))

        player.inventory.count(oreId) < ore -> reject(Rejection.NotEnoughGoods(oreId, player.inventory.count(oreId)))

        player.inventory.count(ItemIds.COAL) < coal ->
            reject(Rejection.NotEnoughGoods(ItemIds.COAL, player.inventory.count(ItemIds.COAL)))

        player.cash < price -> reject(Rejection.NotEnoughCash(needed = price, available = player.cash))

        else -> spend(tunables.errandCost, actor) {
            val inventory = it.inventory.take(oreId, ore).first.take(ItemIds.COAL, coal).first
            it.copy(
                cash = it.cash - price,
                inventory = inventory,
                mining = it.mining.copy(smelting = it.mining.smelting + (bar to (it.mining.smelting[bar] ?: 0) + bars)),
            ).flow(MoneyFlow.SMELTING, -price)
        }
    }
}

/** [Action.BuyMiningGear]: [count] of a [MINING_GEAR] item at the Hardware Store; one hard hat, one lamp. */
internal fun GameState.buyMiningGear(actor: String, itemId: String, count: Long): Outcome {
    val player = player(actor)
    val price = inflated(Catalog.item(itemId).basePrice.toLong()) * count
    val kept = itemId != ItemIds.SUPPORT_BEAM
    return when {
        !tunables.hardwareStoreOpen(player.clock) -> reject(Rejection.HardwareStoreClosed)

        itemId !in MINING_GEAR -> reject(Rejection.NotTraded(itemId))

        count <= 0 || (kept && count != 1L) -> reject(Rejection.InvalidQuantity(count))

        kept && player.inventory.count(itemId) > 0 -> reject(Rejection.AlreadyHeld(itemId))

        player.cash < price -> reject(Rejection.NotEnoughCash(needed = price, available = player.cash))

        else -> spend(tunables.errandCost, actor) {
            it.copy(cash = it.cash - price, inventory = it.inventory.add(itemId, count, date))
                .flow(MoneyFlow.UPGRADES, -price)
        }
    }
}

/** [Action.TreatInjury] at the healer: the healer's fee ([healerFee], [MoneyFlow.HILOT]); no day of rest after. */
internal fun GameState.treatInjury(actor: String): Outcome {
    val player = player(actor)
    if (!player.mining.injured) return reject(Rejection.NotInjured)
    val fee = tunables.healerFee(netWorth(actor))
    return spend(tunables.errandCost, actor) {
        it.charge(fee, unpaidRent = false).copy(mining = it.mining.copy(injured = false)).flow(MoneyFlow.HILOT, -fee)
    }
}

/** The night: bars smelted today join the bag ([NightStep.OVERNIGHT_JOBS]). */
internal fun GameState.smeltedOvernight(player: Player): Player {
    if (player.mining.smelting.isEmpty()) return player
    val bag = player.mining.smelting.entries.fold(player.inventory) { inv, (bar, n) -> inv.add(bar, n, date) }
    return player.copy(inventory = bag, mining = player.mining.copy(smelting = emptyMap()))
}

/**
 * The morning: back home, today's nodes, swings, floors and shoring start again. An injury not treated is the day of
 * rest: the player wakes at half stamina, healed.
 */
internal fun Player.miningMorning(): Player {
    val rested = if (mining.injured && !mustChooseWake) copy(stamina = stamina / 2) else this
    return rested.copy(
        mining = mining.copy(
            atQuarry = false,
            floor = null,
            nodesToday = 0,
            swingsToday = 0,
            rocksBroken = emptyMap(),
            shored = emptySet(),
            warning = false,
            injured = false,
            trip = emptyMap(),
            tripCargoKg = null,
            minedGramsToday = 0,
        ),
    )
}

/** The rock [rock] broken on [floor]: its find carried and counted, the swing counted, [XpAction.MINE]. */
private fun Player.brokeRock(floor: Int, rock: CaveRock, state: GameState): Player = copy(
    mining = mining.copy(
        swingsToday = mining.swingsToday + 1,
        rocksBroken = mining.rocksBroken + (floor to (mining.rocksBroken[floor] ?: 0) + 1),
    ),
).found(rock.itemId, rock.units, state).gainXp(state.tunables, XpAction.MINE)

private fun Player.withWarning(warning: Boolean): Player = copy(mining = mining.copy(warning = warning))

/**
 * Carried out injured (M12): out of the cave and the quarry at [MiningTunables.injuredStamina] stamina, a roll of
 * 0..[MiningTunables.injuredDropMaxPercent] percent of each find carried this trip dropped; no more mining today.
 */
private fun Player.injured(m: MiningTunables, random: SeededRandom): Player {
    val percent = random.nextInt(0, m.injuredDropMaxPercent + 1)
    val bag = mining.trip.entries.fold(inventory) { inv, (itemId, units) ->
        val dropped = minOf(units * percent / 100, inv.count(itemId))
        if (dropped > 0) inv.take(itemId, dropped).first else inv
    }
    return copy(
        stamina = m.injuredStamina,
        inventory = bag,
        mining = mining.copy(
            injured = true,
            warning = false,
            atQuarry = false,
            floor = null,
            trip = emptyMap(),
            tripCargoKg = null,
        ),
    )
}

/** [units] of [itemId] found: what fits in this trip's carry goes to the bag, the rest to quarry storage. */
private fun Player.found(itemId: String, found: Long, state: GameState): Player {
    // The mined set's bonus (CTL-944) comes after the scaling the roll already had, rounded down to whole kg.
    val units = if (setComplete(
            CollectionSet.MINED,
        )
    ) {
        found * state.tunables.collection.minedFindPercent / 100
    } else {
        found
    }
    val fits = minOf(units, (state.tunables.carryGrams(this) - carriedGrams).coerceAtLeast(0) / unitGrams(itemId))
    val stored = units - fits
    val carried = (if (fits > 0) carried(itemId, fits, state) else this)
        .let { if (units > 0) it.bookFound(itemId, Quality.NORMAL, units, state.date.day) else it }
    return carried.copy(
        mining = carried.mining.copy(
            trip = if (fits >
                0
            ) {
                carried.mining.trip + (itemId to (carried.mining.trip[itemId] ?: 0) + fits)
            } else {
                carried.mining.trip
            },
            storage = if (stored > 0) {
                carried.mining.storage + (itemId to (carried.mining.storage[itemId] ?: 0) + stored)
            } else {
                carried.mining.storage
            },
            minedGramsToday = carried.mining.minedGramsToday + units * unitGrams(itemId),
        ),
    )
}

private fun Player.carried(itemId: String, units: Long, state: GameState): Player =
    copy(inventory = inventory.add(itemId, units, state.date))

/** One unit of [itemId] in grams (its catalog weight). */
private fun unitGrams(itemId: String): Long = floor(Catalog.item(itemId).weightKg * GRAMS_PER_KG + 0.5).toLong()

private fun pick(finds: List<MiningFind>, random: SeededRandom): MiningFind {
    var roll = random.nextInt(0, finds.sumOf { it.weight })
    finds.forEach { find ->
        roll -= find.weight
        if (roll < 0) return find
    }
    return finds.last()
}

private fun roll(find: MiningFind, random: SeededRandom): Long =
    find.min + random.nextInt(0, (find.max - find.min).toInt() + 1)

/**
 * [units] rolled, as found: [percent] of them ([MiningTunables.mineKgPercent] unless a deep floor's
 * [MiningTunables.findPercent] says otherwise), the part unit one more at its share of a roll from [random] (no roll
 * when there is no part, so 100% finds exactly what was rolled).
 */
internal fun MiningTunables.scaled(units: Long, random: SeededRandom, percent: Int = mineKgPercent): Long {
    val hundredths = units * percent
    val part = (hundredths % 100).toInt()
    return hundredths / 100 + if (part > 0 && random.nextInt(0, 100) < part) 1 else 0
}

/** The seed of [actor]'s [swing]-th swing today: the world seed, the day and the player only. */
private fun GameState.swingSeed(actor: String, swing: Int): Int =
    mix(mix(mix(mix(worldSeed, SWING_STREAM), date.day), minerSalt(actor)), swing)

private fun minerSalt(id: String): Int = id.fold(MINER_SALT) { h, c -> h * 31 + c.code }

private const val GRAMS_PER_KG = 1_000L

/** Salts for mining's own streams. */
private const val FLOOR_STREAM = 0x0CA7_F100
private const val SWING_STREAM = 0x05A1_4C9E
private const val MINER_SALT = 0x0717_E5A1

/**
 * [Action.SetCaveDanger]: the world's [MiningTunables.danger], set by a human player with no clock or stamina; refused
 * while any player is in the cave (a swing's chance never changes under it). Saved with the tunables.
 */
internal fun GameState.setCaveDanger(actor: String, danger: MiningDanger): Outcome = when {
    !player(actor).human -> reject(Rejection.HumansOnly)
    players.any { it.mining.floor != null } -> reject(Rejection.DangerLocked)
    else -> Outcome(copy(tunables = tunables.copy(mining = tunables.mining.copy(danger = danger))))
}
