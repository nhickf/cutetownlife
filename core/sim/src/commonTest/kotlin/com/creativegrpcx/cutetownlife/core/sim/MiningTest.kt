package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Season
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.AMETHYST
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.CLAY
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.COAL
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.COPPER_BAR
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.COPPER_ORE
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.GRAVEL
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.HARD_HAT
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.IRON_ORE
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.LAMP
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.QUARTZ
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.SILVER_ORE
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.STONE
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.SUPPORT_BEAM
import kotlin.math.floor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

/** CTL-703: mining in the engine (Design Reviews F2, M12, M13). */
class MiningTest {
    private val GameState.player: Player get() = players.single()

    private fun GameState.withPlayer(change: (Player) -> Player) = copy(players = listOf(change(player)))

    private fun GameState.withMining(change: (MiningGear) -> MiningGear) =
        withPlayer { it.copy(mining = change(it.mining)) }

    private fun GameState.act(action: Action): GameState {
        val outcome = reduce(this, action)
        assertNull(outcome.rejection, "$action")
        return outcome.state
    }

    private fun GameState.refused(action: Action): Rejection? = reduce(this, action).rejection

    private fun tunables(
        danger: MiningDanger = MiningDanger.MILD,
        change: (MiningTunables) -> MiningTunables = {
            it
        },
    ) = asRolled.copy(mining = change(asRolled.mining.copy(danger = danger)))

    /** The doc's finds as written: units found as rolled (the default finds [MiningTunables.mineKgPercent] of them). */
    private val asRolled =
        Balance.DEFAULT.copy(mining = Balance.DEFAULT.mining.copy(mineKgPercent = 100, deepFindPercent = 100))

    /** A worker with the pass and the road built, at 06:00 in the village, with stamina to spare. */
    private fun villager(seed: Int = 1, tunables: Tunables = asRolled): GameState =
        GameState.newWorker(seed, tunables).build(TownProject.QUARRY_ROAD)
            .withPlayer { it.copy(clock = Clock.at(6, 0), stamina = 500, cash = 10_000) }
            .withMining { it.copy(pass = true) }

    /** [villager] at the quarry. */
    private fun atQuarry(seed: Int = 1, tunables: Tunables = asRolled): GameState =
        villager(seed, tunables).withMining { it.copy(atQuarry = true) }

    /** [atQuarry] on cave [floor]. */
    private fun onFloor(floor: Int, seed: Int = 1, tunables: Tunables = asRolled): GameState =
        atQuarry(seed, tunables).withMining { it.copy(floor = floor) }

    @Test
    fun theBackpackIsBoughtAtTheHardwareStoreForGood() {
        val shopOpen = villager().withPlayer { it.copy(clock = Clock.at(9, 0)) }
        val bought = shopOpen.act(Action.BuyBackpack)
        assertTrue(bought.player.mining.backpack)
        assertEquals(-800, bought.player.flowsToday[MoneyFlow.UPGRADES])
        assertEquals(Rejection.AlreadyHasBackpack, bought.refused(Action.BuyBackpack))
        assertEquals(
            Rejection.NotEnoughCash(needed = 800, available = 100),
            shopOpen.withPlayer { it.copy(cash = 100) }.refused(Action.BuyBackpack),
        )
        assertEquals(
            Rejection.HardwareStoreClosed,
            villager().withPlayer { it.copy(clock = Clock.at(23, 0)) }.refused(Action.BuyBackpack),
        )
    }

    @Test
    fun theQuarryNeedsTheRoadAndThePass() {
        val noRoad = GameState.newWorker(seed = 1).withPlayer { it.copy(clock = Clock.at(6, 0)) }
        assertEquals(Rejection.QuarryClosed, noRoad.refused(Action.GoToQuarry()))
        val road = noRoad.build(TownProject.QUARRY_ROAD)
        assertEquals(Rejection.NoQuarryPass, road.refused(Action.GoToQuarry()))

        val passed = road.act(Action.BuyQuarryPass)
        assertTrue(passed.player.mining.pass)
        assertEquals(-1_000, passed.player.flowsToday[MoneyFlow.PERMITS])
        assertEquals(Rejection.AlreadyHasQuarryPass, passed.refused(Action.BuyQuarryPass))

        val jeep = passed.act(Action.GoToQuarry())
        assertTrue(jeep.player.mining.atQuarry)
        assertEquals(passed.player.clock + 40, jeep.player.clock)
        assertEquals(-25, jeep.player.flowsToday[MoneyFlow.FARES])
        assertEquals(Rejection.AlreadyAtQuarry, jeep.refused(Action.GoToQuarry()))

        val walked = passed.act(Action.GoToQuarry(walk = true))
        assertEquals(passed.player.clock + 60, walked.player.clock)
        assertNull(walked.player.flowsToday[MoneyFlow.FARES])

        val back = jeep.act(Action.LeaveQuarry())
        assertFalse(back.player.mining.atQuarry)
        assertEquals(-50, back.player.flowsToday[MoneyFlow.FARES])
    }

    @Test
    fun theOpenQuarryHasTenNodesADayOfThreeToSixKg() {
        var s = atQuarry()
        repeat(10) {
            val before = s.player
            s = s.act(Action.MineNode)
            assertEquals(before.clock + 5, s.player.clock)
            assertEquals(before.stamina - 8, s.player.stamina)
            fun Player.held() = listOf(STONE, GRAVEL, CLAY).sumOf { inventory.count(it) + (mining.storage[it] ?: 0) }
            val found = s.player.held() - before.held()
            assertTrue(found in 3L..6L, "found $found")
        }
        assertEquals(Rejection.NoNodesLeft(10), s.refused(Action.MineNode))
        assertEquals(Rejection.NotAtQuarry, villager().refused(Action.MineNode))
        // The nodes respawn each morning, and the morning is at home.
        val morning = s.act(Action.Sleep)
        assertEquals(0, morning.player.mining.nodesToday)
        assertFalse(morning.player.mining.atQuarry)
    }

    @Test
    fun floorFindsFollowTheirBand() {
        val bands = mapOf(
            1..10 to setOf(STONE, COAL, COPPER_ORE),
            11..14 to setOf(IRON_ORE, QUARTZ),
            15..20 to setOf(IRON_ORE, SILVER_ORE, AMETHYST),
        )
        bands.forEach { (floors, finds) ->
            val seen = (1..60).flatMap { seed ->
                floors.flatMap { floor -> villager(seed).caveFloor(SOLO_PLAYER_ID, floor) }
            }
            assertTrue(seen.all { it.itemId in finds }, "$floors: ${seen.map { it.itemId }.toSet()}")
            assertEquals(finds, seen.map { it.itemId }.toSet())
        }
        val counts = (1..200).map { villager(it).caveFloor(SOLO_PLAYER_ID, 3).size }
        assertTrue(counts.all { it in 8..12 })
        assertEquals((8..12).toSet(), counts.toSet())
    }

    @Test
    fun aRockShowsTheLadderAtFifteenPercent() {
        val rocks = (1..500).flatMap { seed -> (1..20).flatMap { villager(seed).caveFloor(SOLO_PLAYER_ID, it) } }
        val percent = rocks.count { it.ladder } * 100.0 / rocks.size
        assertTrue(percent in 13.5..16.5, "ladder on $percent% of rocks")
    }

    @Test
    fun theSameSeedAndPlayerGetTheSameFloor() {
        val a = villager(seed = 7)
        assertEquals(a.caveFloor(SOLO_PLAYER_ID, 4), villager(seed = 7).caveFloor(SOLO_PLAYER_ID, 4))
        // Another player, another day or another world gets a floor of its own.
        assertNotEquals(a.caveFloor(SOLO_PLAYER_ID, 4), a.caveFloor("p2", 4))
        assertNotEquals(a.caveFloor(SOLO_PLAYER_ID, 4), a.copy(date = GameDate(2)).caveFloor(SOLO_PLAYER_ID, 4))
        assertNotEquals(a.caveFloor(SOLO_PLAYER_ID, 4), villager(seed = 8).caveFloor(SOLO_PLAYER_ID, 4))
        // Breaking the floor's rocks finds what the floor holds, in order.
        var s = a.withMining { it.copy(atQuarry = true) }.act(Action.EnterCave())
        a.caveFloor(SOLO_PLAYER_ID, 1).forEach { rock ->
            val before = s.player.inventory.count(rock.itemId) + (s.player.mining.storage[rock.itemId] ?: 0)
            s = s.act(Action.MineRock)
            val after = s.player.inventory.count(rock.itemId) + (s.player.mining.storage[rock.itemId] ?: 0)
            assertEquals(rock.units, after - before)
        }
        assertEquals(Rejection.NoRocksLeft, s.refused(Action.MineRock))
    }

    @Test
    fun theLadderLeadsDownAndEveryFifthFloorKeepsAnElevator() {
        val seed = (1..500).first { villager(it).caveFloor(SOLO_PLAYER_ID, 4).any { rock -> rock.ladder } }
        val floor4 = onFloor(4, seed)
        assertEquals(Rejection.NoLadder, floor4.refused(Action.DescendLadder))
        val ladderAt = floor4.caveFloor(SOLO_PLAYER_ID, 4).indexOfFirst { it.ladder }
        val found = floor4.withMining { it.copy(rocksBroken = mapOf(4 to ladderAt + 1)) }
        val down = found.act(Action.DescendLadder)
        assertEquals(5, down.player.mining.floor)
        assertEquals(5, down.player.mining.elevator)

        assertEquals(Rejection.NoElevator(5), atQuarry().refused(Action.EnterCave(5)))
        assertEquals(Rejection.NoElevator(3), atQuarry().refused(Action.EnterCave(3)))
        val elevator = atQuarry().withMining { it.copy(elevator = 5) }
        assertEquals(5, elevator.act(Action.EnterCave(5)).player.mining.floor)
        assertEquals(Rejection.NoElevator(10), elevator.refused(Action.EnterCave(10)))
        assertEquals(Rejection.DeepestFloor(40), onFloor(40).refused(Action.DescendLadder))
    }

    @Test
    fun mineKgPercentScalesEveryFind() {
        assertEquals(2_150, Balance.DEFAULT.mining.mineKgPercent)
        val triple = asRolled.copy(mining = asRolled.mining.copy(mineKgPercent = 300))
        // A whole multiple: every rock finds exactly that many times what was rolled, ladders where they were.
        (1..40).forEach { seed ->
            val rolled = villager(seed).caveFloor(SOLO_PLAYER_ID, 3)
            val found = villager(seed, triple).caveFloor(SOLO_PLAYER_ID, 3)
            assertEquals(rolled.map { it.copy(units = it.units * 3) }, found)
        }
        fun Player.nodeKg() = listOf(STONE, GRAVEL, CLAY).sumOf { inventory.count(it) + (mining.storage[it] ?: 0) }
        assertEquals(
            atQuarry(tunables = asRolled).act(Action.MineNode).player.nodeKg() * 3,
            atQuarry(tunables = triple).act(Action.MineNode).player.nodeKg(),
        )
        // A part unit is one more at its share: 150% of a single copper ore is 1 or 2, 1.5 on average.
        val half = asRolled.mining.copy(mineKgPercent = 150)
        val units = (1..2_000).map { half.scaled(1, SeededRandom(it)) }
        assertEquals(setOf(1L, 2L), units.toSet())
        assertTrue(units.average() in 1.45..1.55, "average ${units.average()}")
        // At 100% nothing is rolled: the stream moves on exactly as before.
        val random = SeededRandom(9)
        assertEquals(4, asRolled.mining.scaled(4, random))
        assertEquals(SeededRandom(9).nextInt(0, 1_000), random.nextInt(0, 1_000))
    }

    @Test
    fun deepFloorsFindDeepFindPercentMore() {
        assertEquals(38, Balance.DEFAULT.mining.deepFindPercent)
        assertEquals(11, DEEP_FIND_FLOOR)
        // CTL-839: from floor 11 down a rock finds deepFindPercent of mineKgPercent; above it, and at the nodes, as before.
        val m = Balance.DEFAULT.mining
        assertEquals(2_150, m.findPercent(0))
        assertEquals(2_150, m.findPercent(10))
        assertEquals(817, m.findPercent(11))
        assertEquals(817, m.findPercent(20))
        val tripled = asRolled.copy(mining = asRolled.mining.copy(mineKgPercent = 300))
        val deepThird = tripled.copy(mining = tripled.mining.copy(deepFindPercent = 200))
        (1..40).forEach { seed ->
            // A whole multiple again: floor 11's rocks find 2 x 3 times what was rolled, floor 10's 3 times.
            val rolled11 = villager(seed).caveFloor(SOLO_PLAYER_ID, 11)
            assertEquals(
                rolled11.map {
                    it.copy(units = it.units * 6)
                },
                villager(seed, deepThird).caveFloor(SOLO_PLAYER_ID, 11),
            )
            val rolled10 = villager(seed).caveFloor(SOLO_PLAYER_ID, 10)
            assertEquals(
                rolled10.map {
                    it.copy(units = it.units * 3)
                },
                villager(seed, deepThird).caveFloor(SOLO_PLAYER_ID, 10),
            )
        }
        // At 100 the deep floors find exactly what mineKgPercent alone would.
        val plain = Balance.DEFAULT.copy(mining = Balance.DEFAULT.mining.copy(deepFindPercent = 100))
        assertEquals(plain.mining.mineKgPercent, plain.mining.findPercent(15))
    }

    @Test
    fun deeperFloorsCostMoreStaminaASwing() {
        val t = Balance.DEFAULT
        assertEquals(Cost(5, 8), t.swingCost(0))
        assertEquals(Cost(5, 8), t.swingCost(9))
        assertEquals(Cost(5, 9), t.swingCost(10))
        assertEquals(Cost(5, 10), t.swingCost(20))
        val s = onFloor(12)
        assertEquals(s.player.stamina - 9, s.act(Action.MineRock).player.stamina)
    }

    @Test
    fun theCaveClosesOnTyphoonDays() {
        listOf(StormStrength.TYPHOON, StormStrength.SUPER_TYPHOON).forEach { strength ->
            val storm = Storm(strength, GameDate.FIRST, GameDate.FIRST, 30)
            assertEquals(Rejection.CaveClosed, atQuarry().copy(stormToday = storm).refused(Action.EnterCave()))
        }
        val storm = Storm(StormStrength.STORM, GameDate.FIRST, GameDate.FIRST, 10)
        assertEquals(1, atQuarry().copy(stormToday = storm).act(Action.EnterCave()).player.mining.floor)
    }

    @Test
    fun theCaveInChanceFollowsDepthSeasonAndTheHardHat() {
        val dry = villager()
        val p = dry.player
        assertEquals(50, dry.caveInBasisPoints(p, 1))
        assertEquals(60, dry.caveInBasisPoints(p, 10))
        assertEquals(70, dry.caveInBasisPoints(p, 20))
        val rainy = dry.copy(date = GameDate(GameDate.DAYS_PER_SEASON + 1))
        assertEquals(Season.RAINY, rainy.date.season)
        assertEquals(75, rainy.caveInBasisPoints(p, 1))
        val hat = p.copy(inventory = p.inventory.add(HARD_HAT, 1, dry.date))
        assertEquals(25, dry.caveInBasisPoints(hat, 1))
        val off = GameState.newWorker(1, tunables(MiningDanger.OFF))
        assertEquals(0, off.caveInBasisPoints(off.player, 20))
    }

    /** Every swing rolls a cave-in. */
    private fun alwaysCaveIn(danger: MiningDanger = MiningDanger.MILD, injury: Int = 100) =
        tunables(danger) { it.copy(caveInBasisPoints = 10_000, keepSwingingInjuryPercent = injury) }

    @Test
    fun aCaveInWarnsFirstAndBlocksEverythingButTheThreeAnswers() {
        val s = onFloor(3, tunables = alwaysCaveIn()).act(Action.MineRock)
        assertTrue(s.player.mining.warning)
        assertEquals(1, s.player.mining.rocksBroken[3]) // the swing that warned was made
        listOf(Action.MineRock, Action.LeaveCave, Action.Sleep, Action.Walk(5), Action.LeaveQuarry()).forEach {
            assertEquals(Rejection.CaveInWarning, s.refused(it), "$it")
        }
        val stepped = s.act(Action.StepBack)
        assertFalse(stepped.player.mining.warning)
        assertNull(stepped.player.mining.floor)
        assertEquals(s.player.clock, stepped.player.clock) // the clock waited
        assertEquals(Rejection.NoCaveInWarning, stepped.refused(Action.StepBack))
        assertEquals(Rejection.NoCaveInWarning, stepped.refused(Action.KeepSwinging))
    }

    @Test
    fun theLampWarnsBeforeTheSwing() {
        val s = onFloor(3, tunables = alwaysCaveIn())
            .withPlayer { it.copy(inventory = it.inventory.add(LAMP, 1, GameDate.FIRST)) }
        val warned = s.act(Action.MineRock)
        assertTrue(warned.player.mining.warning)
        assertNull(warned.player.mining.rocksBroken[3])
        assertEquals(s.player.clock, warned.player.clock)
        assertEquals(s.player.stamina, warned.player.stamina)
    }

    @Test
    fun shoringUpUsesABeamAndMakesTheFloorSafeForTheDay() {
        val warned = onFloor(3, tunables = alwaysCaveIn()).act(Action.MineRock)
        assertEquals(Rejection.NotEnoughGoods(SUPPORT_BEAM, 0), warned.refused(Action.ShoreUp))
        val beam = warned.withPlayer { it.copy(inventory = it.inventory.add(SUPPORT_BEAM, 2, GameDate.FIRST)) }
        val shored = beam.act(Action.ShoreUp)
        assertFalse(shored.player.mining.warning)
        assertEquals(1, shored.player.inventory.count(SUPPORT_BEAM))
        assertEquals(setOf(3), shored.player.mining.shored)
        val swung = shored.act(Action.MineRock)
        assertFalse(swung.player.mining.warning)
        assertFalse(swung.player.mining.injured)
    }

    @Test
    fun onlyKeepSwingingInjuresAndOnlyWithDangerReal() {
        val real = onFloor(3, tunables = alwaysCaveIn(MiningDanger.REAL))
            .withMining { it.copy(trip = mapOf(COPPER_ORE to 10)) }
            .withPlayer { it.copy(inventory = it.inventory.add(COPPER_ORE, 10, GameDate.FIRST)) }
        val warned = real.act(Action.MineRock)
        assertFalse(warned.player.mining.injured)
        assertFalse(warned.act(Action.StepBack).player.mining.injured)

        val hurt = warned.act(Action.KeepSwinging)
        val p = hurt.player
        assertTrue(p.mining.injured)
        assertEquals(20, p.stamina)
        assertFalse(p.mining.atQuarry)
        assertNull(p.mining.floor)
        assertFalse(p.mining.warning)
        // Up to 30% of the trip's finds are dropped (the swing's own find may add a copper ore).
        assertTrue(p.inventory.count(COPPER_ORE) >= 7, "kept ${p.inventory.count(COPPER_ORE)}")
        assertEquals(Rejection.Injured, hurt.refused(Action.GoToQuarry()))

        // Mild warns the same way but never injures, however often the player keeps swinging.
        (1..50).forEach { seed ->
            val mild = onFloor(3, seed, alwaysCaveIn(MiningDanger.MILD)).act(Action.MineRock).act(Action.KeepSwinging)
            assertFalse(mild.player.mining.injured)
            assertFalse(mild.player.mining.warning) // answered; the next swing rolls again
            assertTrue(mild.act(Action.MineRock).player.mining.warning)
        }
        // Off: no cave-ins at all.
        val off = onFloor(3, tunables = alwaysCaveIn(MiningDanger.OFF)).act(Action.MineRock)
        assertFalse(off.player.mining.warning)
    }

    @Test
    fun anInjuryIsADayOfRestOrTheHealer() {
        val injured = villager().withMining { it.copy(injured = true) }
        val rested = injured.act(Action.Sleep)
        assertEquals(Balance.MAX_STAMINA / 2, rested.player.stamina)
        assertFalse(rested.player.mining.injured)

        val treated = injured.act(Action.TreatInjury)
        assertFalse(treated.player.mining.injured)
        assertTrue((treated.player.flowsToday[MoneyFlow.HILOT] ?: 0) < 0)
        assertEquals(Rejection.NotInjured, treated.refused(Action.TreatInjury))
    }

    @Test
    fun whatDoesNotFitGoesToQuarryStorageForCollectionOrDelivery() {
        val full = atQuarry().withMining { it.copy(trip = mapOf(STONE to 18)) }
            .withPlayer { it.copy(inventory = it.inventory.add(STONE, 18, GameDate.FIRST)) }
        val mined = full.act(Action.MineNode)
        // A node is 3–6 kg: 2 kg fit, the rest goes by mine cart.
        assertEquals(20_000, mined.player.carriedGrams)
        assertTrue(mined.player.mining.storage.values.sum() >= 1)
        assertEquals(Rejection.CarryFull, mined.refused(Action.CollectQuarryStorage))

        // A new trip carries nothing yet: collecting takes what fits.
        val stored = atQuarry().withMining { it.copy(storage = mapOf(STONE to 30)) }
        val collected = stored.act(Action.CollectQuarryStorage)
        assertEquals(20, collected.player.inventory.count(STONE))
        assertEquals(mapOf(STONE to 10L), collected.player.mining.storage)
        // A backpack carries 10 kg more.
        val pack = stored.withMining { it.copy(backpack = true) }.act(Action.CollectQuarryStorage)
        assertEquals(30, pack.player.inventory.count(STONE))
        assertEquals(Rejection.StorageEmpty, pack.refused(Action.CollectQuarryStorage))

        // Delivery: ₱20 per started 50 kg, from anywhere, everything to the bag.
        val far = villager().withMining { it.copy(storage = mapOf(STONE to 101)) }
        assertEquals(60, far.deliveryPrice(far.player))
        val delivered = far.act(Action.DeliverQuarryStorage)
        assertEquals(101, delivered.player.inventory.count(STONE))
        assertTrue(delivered.player.mining.storage.isEmpty())
        assertEquals(-60, delivered.player.flowsToday[MoneyFlow.FARES])
    }

    @Test
    fun sellingToTheFundMovesMoneyOutOfTheFund() {
        val s = villager().withPlayer { it.copy(inventory = it.inventory.add(STONE, 100, GameDate.FIRST)) }
        assertEquals(5_000, s.villageFund)
        val sold = s.act(Action.SellToFund(STONE, 100))
        assertEquals(500, sold.player.flowsToday[MoneyFlow.FUND_SALES])
        assertEquals(s.player.cash + 500, sold.player.cash)
        assertEquals(4_500, sold.villageFund)
        assertEquals(FlowClass.FAUCET, MoneyFlow.FUND_SALES.flowClass)

        val poor = s.copy(villageFund = 499)
        assertEquals(Rejection.FundCantPay(needed = 500, available = 499), poor.refused(Action.SellToFund(STONE, 100)))
        assertEquals(Rejection.NotTraded(CLAY), s.refused(Action.SellToFund(CLAY, 1)))
    }

    @Test
    fun theFundTakesInTheNightsRentAndTaxes() {
        val vendor = GameState.newVendor(seed = 1)
        val night = vendor.act(Action.Sleep)
        val flows = night.lastNight!!.players.single().flows
        val income = FUND_INCOME.sumOf { -(flows[it] ?: 0L) }
        assertTrue(income >= Balance.DEFAULT.stallRent)
        // The AI Chief's first project (CTL-932) takes what the fund holds above its reserve that same night.
        assertEquals(vendor.villageFund + income, night.villageFund + night.townProject!!.funded)
    }

    @Test
    fun theShopsBuyWhatTheyTradeAtTheWholesaleFormula() {
        val bag = Inventory.of(STONE to 10, COPPER_ORE to 5, COPPER_BAR to 1)
        val s = villager().withPlayer { it.copy(clock = Clock.at(9, 0), inventory = bag) }
        val stone = s.act(Action.SellToHardware(STONE, 10))
        // 0.55 × ₱5 less the 12% spread = ₱2.42 a kg.
        assertEquals(24, stone.player.flowsToday[MoneyFlow.SHOP_SALES])
        assertEquals(Rejection.NotTraded(COPPER_ORE), s.refused(Action.SellToHardware(COPPER_ORE, 1)))
        assertEquals(Rejection.NotTraded(STONE), s.refused(Action.SellToJunkshop(STONE, 1)))
        val ore = s.act(Action.SellToJunkshop(COPPER_ORE, 5))
        assertEquals(97, ore.player.flowsToday[MoneyFlow.SHOP_SALES]) // ₱19.36 × 5
        assertEquals(
            Rejection.JunkshopClosed,
            villager().withPlayer {
                it.copy(clock = Clock.at(7, 0), inventory = bag)
            }
                .refused(Action.SellToJunkshop(COPPER_ORE, 1)),
        )
    }

    @Test
    fun clayHasAHardwareBuyerAndTheGemsAndSilverOreAJunkshopOneAtSixtyPercent() {
        val bag = Inventory.of(CLAY to 10, SILVER_ORE to 10, QUARTZ to 10, AMETHYST to 10)
        val s = villager().withPlayer { it.copy(clock = Clock.at(9, 0), inventory = bag) }
        val t = s.tunables

        fun wholesale(id: String) =
            Pricing.wholesaleSell(Catalog.item(id).basePrice, 1.0, 1.0, t.wholesaleSellDiscountPercent)

        fun paid(out: GameState) = out.player.flowsToday.getValue(MoneyFlow.SHOP_SALES)

        assertEquals(60, t.mining.junkshopPricePercent)
        assertEquals(floor(wholesale(CLAY) * 10 + 0.5).toLong(), paid(s.act(Action.SellToHardware(CLAY, 10))))
        assertEquals(wholesale(CLAY), t.shopPrice(CLAY))
        for (id in listOf(SILVER_ORE, QUARTZ, AMETHYST)) {
            assertEquals(wholesale(id) * 0.6, t.shopPrice(id), 1e-9, id)
            assertEquals(floor(wholesale(id) * 0.6 * 10 + 0.5).toLong(), paid(s.act(Action.SellToJunkshop(id, 10))), id)
            assertEquals(Rejection.NotTraded(id), s.refused(Action.SellToHardware(id, 1)), id)
        }
    }

    @Test
    fun everyMinedGoodButCoalHasABuyer() {
        val m = Balance.DEFAULT.mining
        val mined = (m.nodeFinds + m.floorBands.flatMap { it.finds }).map { it.itemId }.toSet() + m.bars.values
        assertTrue(mined.isNotEmpty())
        for (id in mined - COAL) {
            assertTrue(id in m.hardwareBuys || id in m.junkshopBuys, "$id has no buyer")
        }
        assertTrue(COAL !in m.hardwareBuys && COAL !in m.junkshopBuys)
    }

    @Test
    fun smeltingTurnsFourOreAndACoalIntoABarOvernight() {
        val bag = Inventory.of(COPPER_ORE to 9, COAL to 2)
        val s = villager().withPlayer { it.copy(clock = Clock.at(9, 0), inventory = bag) }
        val smelted = s.act(Action.Smelt(COPPER_ORE, 2))
        assertEquals(1, smelted.player.inventory.count(COPPER_ORE))
        assertEquals(0, smelted.player.inventory.count(COAL))
        assertEquals(-60, smelted.player.flowsToday[MoneyFlow.SMELTING])
        assertEquals(0, smelted.player.inventory.count(COPPER_BAR))
        assertEquals(2, smelted.act(Action.Sleep).player.inventory.count(COPPER_BAR))
        assertEquals(Rejection.NotEnoughGoods(COPPER_ORE, 9), s.refused(Action.Smelt(COPPER_ORE, 3)))
        assertEquals(Rejection.NotTraded(STONE), s.refused(Action.Smelt(STONE, 1)))
    }

    @Test
    fun theGearIsSoldAtTheHardwareStore() {
        val s = villager().withPlayer { it.copy(clock = Clock.at(9, 0)) }
        val beams = s.act(Action.BuyMiningGear(SUPPORT_BEAM, 3))
        assertEquals(3, beams.player.inventory.count(SUPPORT_BEAM))
        assertEquals(-450, beams.player.flowsToday[MoneyFlow.UPGRADES])
        val hat = s.act(Action.BuyMiningGear(HARD_HAT))
        assertEquals(Rejection.AlreadyHeld(HARD_HAT), hat.refused(Action.BuyMiningGear(HARD_HAT)))
        assertEquals(Rejection.InvalidQuantity(2), s.refused(Action.BuyMiningGear(LAMP, 2)))
        assertEquals(Rejection.NotTraded(STONE), s.refused(Action.BuyMiningGear(STONE)))
    }

    @Test
    fun miningNeverMovesTheWeatherOrTheEvents() {
        fun season(mines: Boolean): GameState {
            var s = villager(seed = 11)
            repeat(GameDate.DAYS_PER_SEASON + 2) {
                s = s.withPlayer { it.copy(stamina = 300, mustChooseWake = false) }
                if (mines) {
                    s = s.act(Action.GoToQuarry())
                    repeat(5) { s = s.act(Action.MineNode) }
                    // The cave is closed on typhoon days; a warning is answered by stepping back.
                    s = reduce(s, Action.EnterCave()).state
                    repeat(5) {
                        s = reduce(s, Action.MineRock).state
                        if (s.player.mining.warning) s = s.act(Action.StepBack)
                    }
                }
                s = s.act(Action.Sleep)
            }
            return s
        }
        val mined = season(mines = true)
        val idle = season(mines = false)
        assertTrue(mined.player.xp(Skill.MINING) > idle.player.xp(Skill.MINING))
        assertEquals(idle.rngState, mined.rngState)
        assertEquals(idle.forecast, mined.forecast)
        assertEquals(idle.storms, mined.storms)
        assertEquals(idle.economyEvents, mined.economyEvents)
    }

    @Test
    fun anOldSaveLoadsWithoutMining() {
        val encoded = SaveCodec.encode(GameState.newFarmer(seed = 3))
        val state = Json.parseToJsonElement(encoded).jsonObject.getValue("state").jsonObject
        val tunables = state.getValue("tunables").jsonObject
        val oldTunables = JsonObject(
            tunables - "mining" +
                ("xpPerAction" to JsonObject(tunables.getValue("xpPerAction").jsonObject - "MINE")),
        )
        val players = JsonArray(state.getValue("players").jsonArray.map { JsonObject(it.jsonObject - "mining") })
        val oldState = JsonObject(state - "villageFund" + ("tunables" to oldTunables) + ("players" to players))
        val v10 = JsonObject(mapOf("version" to JsonPrimitive(10), "state" to oldState)).toString()
        val result = SaveCodec.decode(v10)
        assertIs<DecodeResult.Ok>(result)
        assertEquals(10, result.fromVersion)
        val loaded = result.state
        assertEquals(8, loaded.tunables.xpPerAction[XpAction.MINE])
        assertEquals(5_000, loaded.villageFund)
        assertEquals(MiningDanger.MILD, loaded.tunables.mining.danger)
        assertTrue(loaded.players.none { it.mining.pass })
        assertTrue(TownProject.QUARRY_ROAD !in loaded.projects)
    }
}
