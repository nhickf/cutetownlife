package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.BAIT
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.CRAB
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.GIANT_GROUPER
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.MILKFISH
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.ROUND_SCAD
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.SQUID
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.TILAPIA
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.TUNA
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

/** CTL-701: fishing in the engine (Design Review F1). */
class FishingTest {
    private val GameState.player: Player get() = players.single()

    private fun GameState.withPlayer(change: (Player) -> Player) = copy(players = listOf(change(player)))

    private fun GameState.act(action: Action): GameState {
        val outcome = reduce(this, action)
        assertNull(outcome.rejection, "$action")
        return outcome.state
    }

    /** A fisher's XP for [level] in Fishing. */
    private fun Player.atFishing(level: Int): Player =
        copy(skillMilliXp = skillMilliXp + (Skill.FISHING to Balance.XP_FOR_LEVEL[level - 1] * 1_000))

    /** The doc's catch tables as written: grams landed as rolled (the default lands [FishingTunables.fishKgPercent]). */
    private val asRolled = Balance.DEFAULT.copy(fishing = Balance.DEFAULT.fishing.copy(fishKgPercent = 100))

    /** A new fisher on [seed] at 06:00, Fishing [level], on the doc's tables ([asRolled]) unless [tunables] given. */
    private fun fisher(seed: Int = 1, level: Int = 1, tunables: Tunables = asRolled): GameState =
        GameState.newFisher(seed, tunables).withPlayer { it.copy(clock = Clock.at(6, 0)).atFishing(level) }

    /** One cast on each of [seeds] worlds: the casts' results. */
    private fun casts(
        seeds: IntRange = 1..2_000,
        spot: FishingSpot = FishingSpot.POND,
        timing: CastTiming = CastTiming.Auto,
        bait: Boolean = false,
        setup: (GameState) -> GameState = { it },
    ): List<CastResult> = seeds.map { seed ->
        val start = setup(fisher(seed)).let {
            if (bait) it.withPlayer { p -> p.copy(inventory = p.inventory.add(BAIT, 1, it.date)) } else it
        }
        start.act(Action.Cast(spot, timing, bait)).player.fishing.lastCast!!
    }

    private fun List<CastResult>.biteRate(): Double = count { it.itemId != null } * 100.0 / size

    @Test
    fun aNewFisherHasTheRodTheLicenseAndTheBangka() {
        val p = GameState.newFisher(seed = 1).player
        assertEquals(Role.FISHER, p.role)
        assertEquals(3_000, p.cash)
        assertTrue(p.holdsRod && p.fishing.license && p.fishing.smallBangka)
        assertEquals(1, p.tool(Tool.ROD).tier)
        // The tutorial bonus goes to Fishing, the fisher's core skill.
        assertEquals(Balance.DEFAULT.tutorialBonusXp.toLong(), p.xp(Skill.FISHING))
    }

    @Test
    fun theBiteChanceFollowsTheRodAndTheBait() {
        val t = Balance.DEFAULT
        val bamboo = fisher().player
        val tier2 = bamboo.copy(tools = bamboo.tools + (Tool.ROD to HeldTool(tier = 2)))
        assertEquals(60, t.biteChancePercent(bamboo, bait = false))
        assertEquals(75, t.biteChancePercent(bamboo, bait = true))
        assertEquals(70, t.biteChancePercent(tier2, bait = false))
        assertEquals(85, t.biteChancePercent(tier2, bait = true))
        // Rolled: 2,000 casts land near each chance.
        assertEquals(60.0, casts().biteRate(), 3.0)
        assertEquals(75.0, casts(bait = true).biteRate(), 3.0)
        val upgraded = casts { s -> s.withPlayer { it.copy(tools = it.tools + (Tool.ROD to HeldTool(tier = 2))) } }
        assertEquals(70.0, upgraded.biteRate(), 3.0)
    }

    @Test
    fun aCastCostsTwentyMinutesAndEightStaminaWearsTheRodAndUsesTheBait() {
        val start = fisher().withPlayer { it.copy(inventory = it.inventory.add(BAIT, 3, GameDate.FIRST)) }
        val after = start.act(Action.Cast(FishingSpot.POND, bait = true))
        assertEquals(Clock.at(6, 20), after.player.clock)
        assertEquals(start.player.stamina - 8, after.player.stamina)
        assertEquals(HeldTool.MAX_CONDITION - 1, after.player.tool(Tool.ROD).condition)
        assertEquals(2, after.player.inventory.count(BAIT))
        // A worn rod costs 20% more stamina.
        val worn = start.withPlayer { it.copy(tools = it.tools + (Tool.ROD to HeldTool(condition = 40))) }
        assertEquals(start.player.stamina - 10, worn.act(Action.Cast(FishingSpot.POND)).player.stamina)
        // Bait from the bag only.
        assertEquals(
            Rejection.NotEnoughGoods(BAIT, 0),
            reduce(fisher(), Action.Cast(FishingSpot.POND, bait = true)).rejection,
        )
    }

    @Test
    fun aMissPaysOneXpAndABitePaysTheCatchXp() {
        val results = (1..40).map { seed -> fisher(seed).let { it to it.act(Action.Cast(FishingSpot.POND)) } }
        val (missStart, miss) = results.first { (_, after) -> after.player.fishing.lastCast!!.itemId == null }
        val (biteStart, bite) = results.first { (_, after) -> after.player.fishing.lastCast!!.itemId != null }
        // Fishing is the fisher's core skill: +25%.
        assertEquals(
            1_250,
            miss.player.skillMilliXp.getValue(Skill.FISHING) - missStart.player.skillMilliXp.getValue(Skill.FISHING),
        )
        assertEquals(
            10 * 1_250L,
            bite.player.skillMilliXp.getValue(Skill.FISHING) - biteStart.player.skillMilliXp.getValue(Skill.FISHING),
        )
    }

    @Test
    fun aPerfectTimingLandsSilverOrGoldByLevelAndAutoNever() {
        fun qualities(level: Int, timing: CastTiming) =
            casts(1..600, timing = timing) { it.withPlayer { p -> p.atFishing(level) } }
                .filter { it.itemId != null }.map { it.quality }
        // AUTO and a score below 90 land normal fish only.
        assertTrue(qualities(10, CastTiming.Auto).all { it == Quality.NORMAL })
        assertTrue(qualities(10, CastTiming.Score(89)).all { it == Quality.NORMAL })
        // Perfect: silver at Fishing 1 (no gold before level 3, as crops); some gold at Fishing 10 (15%).
        assertTrue(qualities(1, CastTiming.Score(90)).all { it == Quality.SILVER })
        val top = qualities(10, CastTiming.Score(100))
        assertTrue(top.none { it == Quality.NORMAL })
        assertEquals(15.0, top.count { it == Quality.GOLD } * 100.0 / top.size, 5.0)
        assertEquals(
            Rejection.InvalidTiming(101),
            reduce(fisher(), Action.Cast(FishingSpot.POND, CastTiming.Score(101))).rejection,
        )
    }

    @Test
    fun aPerfectCatchPaysFiveXpMore() {
        val seed = (1..40).first {
            fisher(it).act(Action.Cast(FishingSpot.POND)).player.fishing.lastCast!!.itemId !=
                null
        }
        val auto = fisher(seed).act(Action.Cast(FishingSpot.POND)).player.skillMilliXp.getValue(Skill.FISHING)
        val perfect = fisher(seed).act(Action.Cast(FishingSpot.POND, CastTiming.Score(95)))
        assertEquals(Quality.SILVER, perfect.player.fishing.lastCast!!.quality)
        assertEquals(auto + 5 * 1_250, perfect.player.skillMilliXp.getValue(Skill.FISHING))
    }

    @Test
    fun spotsRefuseBeforeTheirLevelOrHours() {
        val level1 = fisher()
        assertEquals(Rejection.SkillTooLow(Skill.FISHING, 2), reduce(level1, Action.Cast(FishingSpot.RIVER)).rejection)
        val level2 = fisher(level = 2)
        assertNull(reduce(level2, Action.Cast(FishingSpot.RIVER)).rejection)
        // The river: the last cast ends by 19:00.
        val late = level2.withPlayer { it.copy(clock = Clock.at(18, 45)) }
        assertEquals(Rejection.SpotClosed(FishingSpot.RIVER), reduce(late, Action.Cast(FishingSpot.RIVER)).rejection)
        assertNull(
            reduce(
                late.withPlayer {
                    it.copy(clock = Clock.at(18, 40))
                },
                Action.Cast(FishingSpot.RIVER),
            ).rejection,
        )
        // The pond takes casts after midnight.
        assertNull(
            reduce(
                level1.withPlayer {
                    it.copy(clock = Clock.at(1, 0))
                },
                Action.Cast(FishingSpot.POND),
            ).rejection,
        )
        // The river needs the small bangka.
        val noBoat = level2.withPlayer { it.copy(fishing = it.fishing.copy(smallBangka = false)) }
        assertEquals(Rejection.NoBangka, reduce(noBoat, Action.Cast(FishingSpot.RIVER)).rejection)
        // The coast stays closed until the fishing pier is built.
        assertEquals(Rejection.SpotClosed(FishingSpot.COAST), reduce(level1, Action.Cast(FishingSpot.COAST)).rejection)
        assertNull(reduce(level1.build(TownProject.FISHING_PIER), Action.Cast(FishingSpot.COAST)).rejection)
        // Deep sea: Fishing 8, a trip boarded by 14:00, casts while at sea.
        assertEquals(Rejection.SkillTooLow(Skill.FISHING, 8), reduce(fisher(level = 7), Action.DeepSeaTrip).rejection)
        val sailor = fisher(level = 8)
        assertEquals(Rejection.NotAtSea, reduce(sailor, Action.Cast(FishingSpot.DEEP_SEA)).rejection)
        val afternoon = sailor.withPlayer { it.copy(clock = Clock.at(14, 10)) }
        assertEquals(Rejection.SpotClosed(FishingSpot.DEEP_SEA), reduce(afternoon, Action.DeepSeaTrip).rejection)
        // Without a rod or a license, no cast anywhere.
        assertEquals(Rejection.NoRod, reduce(GameState.newFarmer(1), Action.Cast(FishingSpot.POND)).rejection)
        val unlicensed = level1.withPlayer { it.copy(fishing = it.fishing.copy(license = false)) }
        assertEquals(Rejection.NoFishingLicense, reduce(unlicensed, Action.Cast(FishingSpot.POND)).rejection)
    }

    @Test
    fun aDeepSeaTripCostsItsFareAndAllowsCastsForTwoHours() {
        val out = fisher(level = 8).act(Action.DeepSeaTrip)
        assertEquals(3_000 - 300, out.player.cash)
        assertEquals(-300, out.player.flowsToday[MoneyFlow.FARES])
        assertEquals(Clock.at(8, 0), out.player.fishing.atSeaUntil)
        assertEquals(Rejection.AlreadyAtSea, reduce(out, Action.DeepSeaTrip).rejection)
        // Six 20-minute casts fit; the seventh would end after the boat is back.
        val six = (1..6).fold(out) { s, _ -> s.act(Action.Cast(FishingSpot.DEEP_SEA)) }
        assertEquals(Rejection.NotAtSea, reduce(six, Action.Cast(FishingSpot.DEEP_SEA)).rejection)
        // Tuna below Fishing 9; the grouper joins from 9.
        val atSea =
            casts(1..400, FishingSpot.DEEP_SEA) { it.withPlayer { p -> p.atFishing(8) }.act(Action.DeepSeaTrip) }
        assertEquals(setOf(TUNA), atSea.mapNotNull { it.itemId }.toSet())
        assertTrue(atSea.filter { it.itemId != null }.all { it.grams in 1_000L..4_000L })
        val expert =
            casts(1..2_000, FishingSpot.DEEP_SEA) { it.withPlayer { p -> p.atFishing(9) }.act(Action.DeepSeaTrip) }
        assertTrue(GIANT_GROUPER in expert.mapNotNull { it.itemId })
    }

    @Test
    fun eachSpotLandsItsOwnTable() {
        val pond = casts(1..300).filter { it.itemId != null }
        assertTrue(pond.all { it.itemId == TILAPIA && it.grams in 300L..800L })
        val river = casts(1..1_000, FishingSpot.RIVER) {
            it.withPlayer { p -> p.atFishing(2) }
        }.mapNotNull { it.itemId }
        assertEquals(70.0, river.count { it == MILKFISH } * 100.0 / river.size, 5.0)
        assertEquals(setOf(MILKFISH, TILAPIA), river.toSet())
        // The coast: round scad by day; at night from Fishing 4, squid too (a rare fish for the fisher's perk).
        val pier: (GameState) -> GameState = { it.build(TownProject.FISHING_PIER) }
        val day = casts(1..300, FishingSpot.COAST, setup = { pier(it).withPlayer { p -> p.atFishing(4) } })
        assertEquals(setOf(ROUND_SCAD), day.mapNotNull { it.itemId }.toSet())
        val night = { level: Int ->
            casts(1..300, FishingSpot.COAST) {
                pier(it).withPlayer { p -> p.atFishing(level).copy(clock = Clock.at(19, 0)) }
            }.mapNotNull { it.itemId }.toSet()
        }
        assertEquals(setOf(ROUND_SCAD), night(3))
        assertEquals(setOf(ROUND_SCAD, SQUID), night(4))
    }

    @Test
    fun fishKgPercentScalesEveryCatchAndTheTrapsCrabs() {
        // CTL-702: the back-solved default (CTL-802: 110) lands 1.1x the rolled grams; the same seed rolls the same fish.
        assertEquals(110, Balance.DEFAULT.fishing.fishKgPercent)
        (1..200).forEach { seed ->
            val rolled = fisher(seed).act(Action.Cast(FishingSpot.POND)).player.fishing.lastCast!!
            val landed = fisher(seed, tunables = Balance.DEFAULT).act(Action.Cast(FishingSpot.POND)).player
                .fishing.lastCast!!
            assertEquals(rolled.itemId, landed.itemId)
            assertEquals((rolled.grams * 110 + 50) / 100, landed.grams)
        }
        val traps = { tunables: Tunables ->
            val set = fisher(level = 5, tunables = tunables).withPlayer { it.copy(clock = Clock.at(9, 0)) }
                .act(Action.BuyTrap).act(Action.SetTrap)
            (1..20).map { seed -> set.copy(worldSeed = seed).act(Action.Sleep).player.fishing.trapGrams }
        }
        assertTrue(traps(asRolled).sum() > 0)
        assertEquals(traps(asRolled).map { (it * 110 + 50) / 100 }, traps(Balance.DEFAULT))
    }

    @Test
    fun theFishersPerkMakesRareFishBiteMore() {
        fun squidShare(role: Role) = casts(1..3_000, FishingSpot.COAST) {
            it.build(TownProject.FISHING_PIER).withPlayer { p ->
                p.atFishing(4).copy(role = role, clock = Clock.at(19, 0))
            }
        }.mapNotNull { it.itemId }.let { landed -> landed.count { it == SQUID } * 100.0 / landed.size }
        // 30 of 100 for anyone; 35 of 105 (33.3%) for the fisher.
        assertEquals(30.0, squidShare(Role.FARMER), 2.5)
        assertEquals(100.0 * 35 / 105, squidShare(Role.FISHER), 2.5)
    }

    @Test
    fun partKilosWaitInTheCreelAndTheNightRoundsThem() {
        val start = fisher()
        val today = start.date
        var p = start.player.landed(TILAPIA, Quality.NORMAL, 600, today)
        assertEquals(0, p.inventory.count(TILAPIA))
        assertEquals(listOf(CreelEntry(TILAPIA, Quality.NORMAL, 600)), p.fishing.creel)
        p = p.landed(TILAPIA, Quality.NORMAL, 700, today)
        assertEquals(1, p.inventory.count(TILAPIA))
        assertEquals(listOf(CreelEntry(TILAPIA, Quality.NORMAL, 300)), p.fishing.creel)
        // A silver fish keeps its own part kilo; the grouper is one piece.
        p = p.landed(TILAPIA, Quality.SILVER, 500, today).landed(GIANT_GROUPER, Quality.NORMAL, 1_000, today)
        assertEquals(1, p.inventory.count(GIANT_GROUPER))
        // At night 300 g rounds down, 500 g up.
        val slept = start.withPlayer { p }.act(Action.Sleep).player
        assertEquals(emptyList(), slept.fishing.creel)
        assertEquals(listOf(Batch(1, today), Batch(1, today, Quality.SILVER)), slept.inventory.batches[TILAPIA])
    }

    @Test
    fun trapsPayTheNextMorning() {
        val t = Balance.DEFAULT.fishing
        val buyer = fisher(level = 5).withPlayer { it.copy(clock = Clock.at(9, 0)) }
        assertEquals(
            Rejection.SkillTooLow(Skill.FISHING, 5),
            reduce(
                fisher(level = 4).withPlayer {
                    it.copy(clock = Clock.at(9, 0))
                },
                Action.BuyTrap,
            ).rejection,
        )
        val four = (1..4).fold(buyer) { s, _ -> s.act(Action.BuyTrap) }
        assertEquals(3_000 - 4 * t.trapPrice, four.player.cash)
        assertEquals(Rejection.TrapLimit(4), reduce(four, Action.BuyTrap).rejection)
        val set = (1..4).fold(four) { s, _ -> s.act(Action.SetTrap) }
        assertEquals(Rejection.NoTrapToSet(4), reduce(set, Action.SetTrap).rejection)
        assertEquals(Rejection.NothingInTraps, reduce(set, Action.CollectTraps).rejection)
        // Over many nights about 40% of the traps hold a crab of 0.3–0.6 kg.
        val nights = (1..300).map { seed -> set.copy(worldSeed = seed).act(Action.Sleep).player.fishing.trapGrams }
        val crabs = nights.sumOf { it } / 450.0 // 450 g a crab on average
        assertEquals(0.4 * 4 * 300, crabs, 60.0)
        val morning = set.act(Action.Sleep).withPlayer { it.copy(stamina = 100, mustChooseWake = false) }
        val grams = morning.player.fishing.trapGrams
        assertEquals(0, morning.player.fishing.trapsSet)
        if (grams == 0L) return
        val collected = morning.act(Action.CollectTraps).player
        assertEquals(0, collected.fishing.trapGrams)
        assertEquals(grams / 1_000, collected.inventory.count(CRAB))
        assertEquals(grams % 1_000, collected.fishing.creel.sumOf { it.grams })
        assertTrue(collected.inventory.batches[CRAB].orEmpty().all { it.acquiredOn == GameDate(2) })
    }

    @Test
    fun fishSpoilAfterTwoDaysAndTheIceBoxKeepsThemTwoMore() {
        fun nightsKept(iceBox: Boolean): Int {
            var s = fisher().withPlayer {
                it.copy(iceBox = iceBox, inventory = it.inventory.add(TILAPIA, 3, GameDate.FIRST))
            }
            var nights = 0
            while (s.player.inventory.count(TILAPIA) > 0) {
                s = s.act(Action.Sleep).withPlayer { it.copy(stamina = 100, mustChooseWake = false) }
                nights++
            }
            return nights
        }
        assertEquals(2, nightsKept(iceBox = false))
        assertEquals(4, nightsKept(iceBox = true))
    }

    @Test
    fun fishAreInTheMarketsAndBaitAtTheCooperative() {
        val t = Balance.DEFAULT
        assertEquals(
            listOf(40L, 25, 25, 10, 6, 10),
            listOf(TILAPIA, MILKFISH, ROUND_SCAD, SQUID, CRAB, TUNA).map {
                t.villageDemand.getValue(it)
            },
        )
        val start = fisher()
        assertTrue(TILAPIA in start.wholesaleStock)
        val withFish = start.withPlayer { it.copy(inventory = it.inventory.add(TILAPIA, 2, GameDate.FIRST)) }
        assertNull(reduce(withFish, Action.SellWholesale(TILAPIA, 1)).rejection)
        val coop = start.withPlayer { it.copy(clock = Clock.at(9, 0)) }.act(Action.BuyBait(10))
        assertEquals(10, coop.player.inventory.count(BAIT))
        assertEquals(3_000 - 50, coop.player.cash)
        assertEquals(-50, coop.player.flowsToday[MoneyFlow.FEED_AND_SEED])
        assertEquals(Rejection.CooperativeClosed, reduce(start, Action.BuyBait(1)).rejection)
    }

    @Test
    fun theTier2RodIsSoldAndRepairedAtTheHardwareStore() {
        val store = fisher().withPlayer { it.copy(clock = Clock.at(9, 0)) }
        val bought = store.act(Action.BuyUpgrade(Upgrade.ROD_2))
        assertEquals(2, bought.player.tool(Tool.ROD).tier)
        assertEquals(3_000 - 800, bought.player.cash)
        val worn = bought.withPlayer { it.copy(tools = it.tools + (Tool.ROD to HeldTool(tier = 2, condition = 30))) }
        assertEquals(3_000 - 800 - 80, worn.act(Action.RepairTool(Tool.ROD)).player.cash)
        // A player without a rod has none to repair, and its property counts no rod.
        val farmer = GameState.newFarmer(1).withPlayer { it.copy(clock = Clock.at(9, 0)) }
        assertEquals(Rejection.NoRod, reduce(farmer, Action.RepairTool(Tool.ROD)).rejection)
        assertEquals(20_000 + 2 * 400L, farmer.propertyValue(farmer.player))
        assertEquals(20_000 + 3 * 400L, store.propertyValue(store.player))
    }

    @Test
    fun theSameSeedCatchesTheSame() {
        fun day(seed: Int): Player = (1..8).fold(fisher(seed)) { s, _ -> s.act(Action.Cast(FishingSpot.POND)) }.player
        assertEquals(day(7), day(7))
        assertTrue((1..10).map { day(it).inventory }.toSet().size > 1)
    }

    @Test
    fun fishingNeverMovesTheWeatherOrTheEvents() {
        // Two fishers on the same world seed for a season: one casts all day, the other only sleeps.
        fun season(fishes: Boolean): GameState {
            var s = GameState.newFisher(seed = 11)
            repeat(GameDate.DAYS_PER_SEASON + 2) {
                s = s.withPlayer { it.copy(stamina = 100, mustChooseWake = false) }
                if (fishes) repeat(6) { s = s.act(Action.Cast(FishingSpot.POND)) }
                s = s.act(Action.Sleep)
            }
            return s
        }
        val fished = season(fishes = true)
        val idle = season(fishes = false)
        assertTrue(fished.player.xp(Skill.FISHING) > idle.player.xp(Skill.FISHING))
        assertEquals(idle.rngState, fished.rngState)
        assertEquals(idle.forecast, fished.forecast)
        assertEquals(idle.weather, fished.weather)
        assertEquals(idle.storms, fished.storms)
        assertEquals(idle.economyEvents, fished.economyEvents)
    }

    @Test
    fun anOldSaveLoadsWithoutFishOrAFisher() {
        val encoded = SaveCodec.encode(GameState.newFarmer(seed = 3))
        val envelope = Json.parseToJsonElement(encoded).jsonObject
        val state = envelope.getValue("state").jsonObject
        val tunables = state.getValue("tunables").jsonObject
        val fish = setOf(TILAPIA, MILKFISH, ROUND_SCAD, SQUID, CRAB, TUNA)
        val oldTunables = JsonObject(
            tunables - "fishing" +
                ("villageDemand" to JsonObject(tunables.getValue("villageDemand").jsonObject - fish)) +
                ("xpPerAction" to JsonObject(tunables.getValue("xpPerAction").jsonObject - setOf("CAST", "CATCH"))) +
                ("householdSpendPerResident" to JsonPrimitive(415)),
        )
        val players = JsonArray(state.getValue("players").jsonArray.map { JsonObject(it.jsonObject - "fishing") })
        val oldState = JsonObject(
            state - setOf("projects") + ("tunables" to oldTunables) + ("players" to players) +
                ("wholesaleStock" to JsonObject(state.getValue("wholesaleStock").jsonObject - fish)),
        )
        val v9 = JsonObject(mapOf("version" to JsonPrimitive(9), "state" to oldState)).toString()
        val result = SaveCodec.decode(v9)
        assertIs<DecodeResult.Ok>(result)
        assertEquals(9, result.fromVersion)
        val loaded = result.state
        assertTrue(loaded.tunables.villageDemand.keys.none { it in fish })
        assertEquals(415, loaded.tunables.householdSpendPerResident)
        assertEquals(1, loaded.tunables.xpPerAction[XpAction.CAST])
        assertTrue(loaded.players.none { it.role == Role.FISHER || it.holdsRod })
        assertEquals(Rejection.NoRod, reduce(loaded, Action.Cast(FishingSpot.POND)).rejection)
        // It plays on: a night runs.
        assertEquals(GameDate(2), reduce(loaded, Action.Sleep).state.date)
    }
}
