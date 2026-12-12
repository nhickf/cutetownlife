package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Season
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.JsonPrimitive

/**
 * CTL-956: the world's drama settings, theft and sickness in the engine: the numbers, the quiet week, one incident a
 * night, LOW and OFF, the theft's target and amount, the door lock and the dog, sickness by season, the lower max
 * stamina, treating it, and the save.
 */
class DramaTest {
    private val rice = ItemIds.RICE
    private val corn = ItemIds.CORN
    private val stone = "stone"

    private fun GameState.p(id: String = "p1"): Player = players.first { it.id == id }

    private fun GameState.withPlayer(id: String = "p1", change: (Player) -> Player) =
        copy(players = players.map { if (it.id == id) change(it) else it })

    private fun GameState.act(action: Action, id: String = "p1"): GameState {
        val outcome = reduce(this, PlayerAction(id, action))
        assertNull(outcome.rejection, "$action")
        return outcome.state
    }

    private fun GameState.refused(action: Action, id: String = "p1"): Rejection? =
        reduce(this, PlayerAction(id, action)).rejection

    private fun GameState.drama(change: (DramaTunables) -> DramaTunables) =
        copy(tunables = tunables.copy(drama = change(tunables.drama)))

    /** A calm farmer alone on [day] (play day [day]), at 09:00, with the chances set to [theft] and [sick] percent. */
    private fun world(day: Int = 20, theft: Int = 0, sick: Int = 0, meals: Int = 0): GameState =
        GameState.newFarmer(1).copy(
            date = GameDate(day),
            forecast = emptyList(),
            tunables = Balance.DEFAULT.copy(
                stormTenthsPerSeason = emptyMap(),
                rainChancePercent = Season.entries.associateWith { 0 },
                drama = DramaTunables(
                    theftChancePercent = theft,
                    sickChancePercent = sick,
                    sickSkippedMealsPercent = maxOf(sick, meals),
                ),
            ),
        ).withPlayer { it.copy(clock = Clock.at(9, 0), inventory = Inventory()) }

    private fun GameState.bag(vararg items: Pair<String, Long>, on: GameDate = date) = withPlayer {
        it.copy(inventory = items.fold(Inventory()) { inv, (id, n) -> inv.add(id, n, on) })
    }

    private fun GameState.chest(vararg items: Pair<String, Long>, on: GameDate = date) = withPlayer {
        it.copy(storage = items.fold(Inventory()) { inv, (id, n) -> inv.add(id, n, on) })
    }

    private fun GameState.night(): GameState = act(Action.Sleep)

    private fun GameState.last(): PlayerNight = lastNight!!.players.single()

    @Test
    fun theDramaNumbers() {
        val d = Balance.DEFAULT.drama
        assertEquals(Politics.DRAMA, d.politics)
        assertEquals(IncidentLevel.NORMAL, d.incidents)
        assertEquals(7, d.incidentQuietDays)
        assertEquals(4, d.theftChancePercent)
        assertEquals(20, d.theftPercent)
        assertEquals(10, d.theftMaxUnits)
        assertEquals(1_200L, d.doorLockPrice)
        assertEquals(2, d.sickChancePercent)
        assertEquals(4, d.sickSkippedMealsPercent)
        assertEquals(2, d.sickDays)
        assertEquals(20, d.sickStamina)
        assertEquals(10, d.sickStaminaFloor)
        assertEquals(30, d.sickTreatMinutes)
        assertEquals(0, Tunables.CONSTRUCTOR_SLOTS_LEFT) // CTL-980 took the last
    }

    @Test
    fun aWhatIfNamesTheEnumByItsName() {
        val t = Balance.DEFAULT.withOverrides(
            mapOf(
                "drama.incidents" to JsonPrimitive("OFF"),
                "drama.politics" to JsonPrimitive("CLEAN"),
            ),
        )
        assertEquals(IncidentLevel.OFF, t.drama.incidents)
        assertEquals(Politics.CLEAN, t.drama.politics)
    }

    @Test
    fun theFirstSevenPlayDaysAreQuiet() {
        for (day in 1..7) {
            val state = world(day = day, theft = 100).bag(rice to 10).night()
            assertNull(state.last().theft, "play day $day")
            assertEquals(10L, state.p().inventory.count(rice))
        }
        // The night of play day 8 can roll.
        val eighth = world(day = 8, theft = 100).bag(rice to 10).night()
        assertNotNull(eighth.last().theft)
        // Play days count from the day the player joined.
        val late = world(day = 20, theft = 100).withPlayer { it.copy(joinedDay = 15) }.bag(rice to 10).night()
        assertNull(late.last().theft)
    }

    @Test
    fun atMostOneIncidentANight() {
        val both = world(theft = 100, sick = 100).bag(rice to 10).night()
        assertNotNull(both.last().theft)
        assertNull(both.last().sick)
        assertNull(both.p().sick)
        // With nothing to steal the same roll is a cold.
        val cold = world(theft = 100, sick = 100).night()
        assertNull(cold.last().theft)
        assertNotNull(cold.last().sick)
    }

    @Test
    fun lowHalvesTheChancesAndOffGivesNone() {
        val player = world().bag(rice to 10).p()
        val normal = Balance.DEFAULT.incidentChances(player, Season.RAINY)
        assertEquals(IncidentChances(4, 6), normal)
        val low = Balance.DEFAULT.copy(drama = DramaTunables(incidents = IncidentLevel.LOW))
        assertEquals(IncidentChances(2, 3), low.incidentChances(player, Season.RAINY))
        val off = Balance.DEFAULT.copy(drama = DramaTunables(incidents = IncidentLevel.OFF))
        assertEquals(IncidentChances(0, 0), off.incidentChances(player, Season.RAINY))
        // Rounded down: LOW turns a chance of 1 into 0.
        val one = Balance.DEFAULT.copy(
            drama = DramaTunables(incidents = IncidentLevel.LOW, theftChancePercent = 1, sickSkippedMealsPercent = 1),
        )
        assertEquals(IncidentChances(0, 0), one.incidentChances(player, Season.DRY))
    }

    @Test
    fun aLowWorldWithAChanceOfOneNeverHasAnIncident() {
        var state = world(theft = 1, sick = 0, meals = 1).drama {
            it.copy(incidents = IncidentLevel.LOW)
        }.bag(rice to 10)
        repeat(8) {
            state = state.night()
            assertNull(state.last().theft)
            assertNull(state.last().sick)
        }
    }

    @Test
    fun anOffWorldNeverHasAnIncident() {
        var state = world(theft = 100, sick = 100).drama { it.copy(incidents = IncidentLevel.OFF) }.bag(rice to 10)
        repeat(3) {
            state = state.night()
            assertNull(state.last().theft)
            assertNull(state.last().sick)
        }
        assertEquals(10L, state.p().inventory.count(rice))
    }

    @Test
    fun neighboursNeverHaveIncidents() {
        val solo = GameState.newSolo(seed = 1, role = Role.FARMER)
        val forced = solo.copy(
            date = GameDate(20),
            tunables = solo.tunables.copy(drama = DramaTunables(theftChancePercent = 100, sickChancePercent = 100)),
            players = solo.players.map { it.copy(inventory = Inventory.of(rice to 10L, on = GameDate(20))) },
        )
        val night = forced.incidentsNight(GameDate(20))
        val neighbours = forced.players.filter { !it.human }.map { it.id }
        assertTrue(neighbours.isNotEmpty())
        assertTrue(night.thefts.keys.none { it in neighbours })
        assertTrue(night.sicknesses.keys.none { it in neighbours })
        assertTrue(night.state.players.filter { !it.human }.all { it.sick == null && it.inventory.count(rice) == 10L })
        assertEquals(setOf(forced.players.first { it.human }.id), night.thefts.keys + night.sicknesses.keys)
    }

    @Test
    fun aThiefTakesAFifthOfTheMostHeldGood() {
        val state = world(theft = 100).bag(rice to 30L, stone to 12L, corn to 5L).night()
        val theft = assertNotNull(state.last().theft)
        assertEquals(Theft(rice, 6, fromChest = false), theft)
        assertEquals(24L, state.p().inventory.count(rice))
        assertEquals(12L, state.p().inventory.count(stone))
        // The notice names the item and the units.
        val notice = state.p().inbox.last { it.kind == NoticeKind.THEFT }
        assertEquals(NoticeFrom.VILLAGE_HALL, notice.from)
        assertEquals(listOf(rice, "6"), notice.args)
    }

    @Test
    fun aThiefTakesAtLeastOneAndAtMostTen() {
        val few = world(theft = 100).bag(rice to 4L).night()
        assertEquals(1L, few.last().theft!!.units)
        val many = world(theft = 100).bag(rice to 100L).night()
        assertEquals(10L, many.last().theft!!.units)
        assertEquals(90L, many.p().inventory.count(rice))
    }

    @Test
    fun theChestIsRobbedBeforeTheBag() {
        val state = world(theft = 100).bag(rice to 50L).chest(corn to 5L, stone to 5L).night()
        val theft = assertNotNull(state.last().theft)
        // The tie in the chest goes to the lowest item id.
        assertEquals(Theft(corn, 1, fromChest = true), theft)
        assertEquals(4L, state.p().storage.count(corn))
        assertEquals(50L, state.p().inventory.count(rice))
        // A chest with nothing a thief takes leaves the bag to rob.
        val tools = world(theft = 100).bag(rice to 50L).chest("bait" to 20L).night()
        assertEquals(Theft(rice, 10, fromChest = false), tools.last().theft)
    }

    @Test
    fun aThiefTakesTheOldestFirst() {
        val day = GameDate(20)
        val state = world(theft = 100).withPlayer {
            it.copy(
                inventory = Inventory().add(rice, 5, GameDate(18)).add(rice, 5, GameDate(19)).add(rice, 10, day),
            )
        }.night()
        assertEquals(4L, state.last().theft!!.units)
        val left = state.p().inventory.batches.getValue(rice)
        assertEquals(listOf(1L, 5L, 10L), left.map { it.quantity })
        assertEquals(listOf(18, 19, 20), left.map { it.acquiredOn.day })
    }

    @Test
    fun aThiefNeverTakesToolsJewelryOrCash() {
        val state = world(theft = 100).bag("bait" to 40L, "support_beam" to 1L, ItemIds.FRIENDSHIP_BRACELET to 3L)
            .withPlayer { it.copy(cash = 5_000, savings = 700) }
        val after = state.night()
        assertNull(after.last().theft)
        assertEquals(40L, after.p().inventory.count("bait"))
        assertEquals(3L, after.p().inventory.count(ItemIds.FRIENDSHIP_BRACELET))
        assertEquals(700L, after.p().savings)
        // Jewelry beside goods: the goods are taken, the jewelry stays.
        val mixed = world(theft = 100).bag(ItemIds.FRIENDSHIP_BRACELET to 30L, rice to 5L).night()
        assertEquals(rice, mixed.last().theft!!.itemId)
        assertEquals(30L, mixed.p().inventory.count(ItemIds.FRIENDSHIP_BRACELET))
        // Nothing held, nothing to steal.
        assertNull(world(theft = 100).night().last().theft)
    }

    @Test
    fun aDoorLockPreventsTheft() {
        val base = world(theft = 100).bag(rice to 10L)
        assertEquals(4, Balance.DEFAULT.incidentChances(base.p(), Season.DRY).theft)
        val locked = base.withPlayer { it.copy(doorLock = true) }
        assertEquals(0, Balance.DEFAULT.incidentChances(locked.p(), Season.DRY).theft)
        assertNull(locked.night().last().theft)
        assertEquals(10L, locked.night().p().inventory.count(rice))
    }

    @Test
    fun aDogAtHomeHalvesTheTheftChance() {
        val base = world().bag(rice to 10L)
        val dog = base.withPlayer { it.withNewPet(PetKind.DOG, "Bantay", 1) }.p()
        assertEquals(2, Balance.DEFAULT.incidentChances(dog, Season.DRY).theft)
        val away = dog.copy(pet = dog.pet!!.copy(atPilar = true))
        assertEquals(4, Balance.DEFAULT.incidentChances(away, Season.DRY).theft)
        val cat = base.withPlayer { it.withNewPet(PetKind.CAT, "Mochi", 1) }.p()
        assertEquals(4, Balance.DEFAULT.incidentChances(cat, Season.DRY).theft)
        // LOW and a dog: 4 / 2 / 2 = 1.
        val low = Balance.DEFAULT.copy(drama = DramaTunables(incidents = IncidentLevel.LOW))
        assertEquals(1, low.incidentChances(dog, Season.DRY).theft)
    }

    @Test
    fun sicknessComesByTheSeasonAndSkippedMeals() {
        val fed = world().p().copy(mealsToday = 2)
        val hungry = fed.copy(mealsToday = 0)
        val t = Balance.DEFAULT
        assertEquals(0, t.incidentChances(fed, Season.DRY).sick)
        assertEquals(0, t.incidentChances(fed, Season.COOL).sick)
        assertEquals(2, t.incidentChances(fed, Season.RAINY).sick)
        assertEquals(2, t.incidentChances(fed, Season.TYPHOON).sick)
        assertEquals(4, t.incidentChances(hungry, Season.DRY).sick)
        assertEquals(4, t.incidentChances(hungry, Season.COOL).sick)
        assertEquals(6, t.incidentChances(hungry, Season.RAINY).sick)
        assertEquals(6, t.incidentChances(hungry, Season.TYPHOON).sick)
        // Already sick: no second cold.
        assertEquals(0, t.incidentChances(hungry.copy(sick = Sickness(21, 22)), Season.RAINY).sick)
        // Seasons by the calendar: day 30 is Rainy.
        assertEquals(Season.RAINY, GameDate(30).season)
    }

    @Test
    fun aColdLastsTwoDaysWithALowerMaxAndEndsTheMorningAfter() {
        var state = world(day = 20, sick = 100).night()
        val cold = assertNotNull(state.last().sick)
        assertEquals(Sickness(since = 21, until = 22), cold)
        assertEquals(cold, state.p().sick)
        val notice = state.p().inbox.last { it.kind == NoticeKind.SICK }
        assertEquals(listOf("22"), notice.args)
        // It wakes with 20 less.
        assertEquals(Balance.MAX_STAMINA - 20, state.p().maxStamina(state.tunables))
        assertEquals(Balance.MAX_STAMINA - 20, state.p().stamina)
        // Day 21 is sick too, with no new cold (chance 0 from now on).
        state = state.drama { it.copy(sickChancePercent = 0, sickSkippedMealsPercent = 0) }.night()
        assertEquals(cold, state.p().sick)
        assertEquals(Balance.MAX_STAMINA - 20, state.p().stamina)
        // The night of day 22 ends it: the next morning the max is back.
        state = state.night()
        assertNull(state.p().sick)
        assertEquals(Balance.MAX_STAMINA, state.p().stamina)
    }

    @Test
    fun theLowerMaxHasAFloor() {
        val state = world(sick = 100).drama { it.copy(sickStamina = 500) }.night()
        assertEquals(10, state.p().maxStamina(state.tunables))
        assertEquals(10, state.p().stamina)
    }

    @Test
    fun lateBedAndPassingOutNeverWakeAboveTheLowerMax() {
        val sick = world().withPlayer { it.copy(sick = Sickness(1, 99)) }
        val t = sick.tunables.copy(lateSleepStamina = 90)
        val late = sick.copy(tunables = t).withPlayer { it.copy(clock = Clock.at(1, 0)) }.night()
        assertEquals(80, late.p().stamina)
        val out = sick.withPlayer { it.copy(clock = Clock(Clock.DAY_LENGTH - 5), stamina = 1) }.act(Action.Walk(5))
        assertTrue(out.p().mustChooseWake)
        assertEquals(80, out.act(Action.ChooseWake(WakeChoice.HEALER)).p().stamina)
        assertEquals(70, out.act(Action.ChooseWake(WakeChoice.REST)).p().stamina)
    }

    @Test
    fun treatingAColdPaysTheHealersFeeAndClearsItAtOnce() {
        val sick = world().withPlayer { it.copy(sick = Sickness(20, 21), cash = 5_000, stamina = 40) }
        val fee = sick.tunables.healerFee(sick.netWorth("p1"))
        val treated = sick.act(Action.TreatSickness)
        val p = treated.p()
        assertNull(p.sick)
        assertEquals(5_000 - fee, p.cash)
        assertEquals(0L, p.debt)
        assertEquals(sick.p().clock + 30, p.clock)
        // The stamina isn't refilled, and no stamina is spent.
        assertEquals(40, p.stamina)
        assertEquals(-fee, p.flowsToday[MoneyFlow.HILOT])
    }

    @Test
    fun treatingAColdIsRefusedWhenNotSickOrBrokeOrLate() {
        val well = world().withPlayer { it.copy(cash = 5_000) }
        assertEquals(Rejection.NotSick, well.refused(Action.TreatSickness))
        val sick = well.withPlayer { it.copy(sick = Sickness(20, 21)) }
        val fee = sick.tunables.healerFee(sick.netWorth("p1"))
        val broke = sick.withPlayer { it.copy(cash = fee - 1) }
        assertEquals(Rejection.NotEnoughCash(needed = fee, available = fee - 1), broke.refused(Action.TreatSickness))
        // No debt in its place: the refusal changes nothing.
        assertEquals(broke, reduce(broke, Action.TreatSickness).state)
        val late = sick.withPlayer { it.copy(clock = Clock(Clock.DAY_LENGTH - 10)) }
        assertEquals(Rejection.TooLate(Clock.DAY_LENGTH + 20), late.refused(Action.TreatSickness))
    }

    @Test
    fun onlyAHumanSetsTheWorldDrama() {
        val solo = GameState.newSolo(seed = 1, role = Role.FARMER)
        val neighbour = solo.players.first { !it.human }
        val human = solo.players.first { it.human }
        assertEquals(
            Rejection.HumansOnly,
            reduce(solo, PlayerAction(neighbour.id, Action.SetWorldDrama(incidents = IncidentLevel.OFF))).rejection,
        )
        assertEquals(DramaTunables(), solo.tunables.drama)
        val set = reduce(solo, PlayerAction(human.id, Action.SetWorldDrama(incidents = IncidentLevel.LOW)))
        assertNull(set.rejection)
        assertEquals(IncidentLevel.LOW, set.state.tunables.drama.incidents)
        assertEquals(Politics.DRAMA, set.state.tunables.drama.politics)
    }

    @Test
    fun theWorldDramaTakesNoClockOrStaminaAndIsSaved() {
        val state = world()
        val set = state.act(Action.SetWorldDrama(politics = Politics.CLEAN, incidents = IncidentLevel.OFF))
        assertEquals(Politics.CLEAN, set.tunables.drama.politics)
        assertEquals(IncidentLevel.OFF, set.tunables.drama.incidents)
        assertEquals(state.p().clock, set.p().clock)
        assertEquals(state.p().stamina, set.p().stamina)
        // Nulls leave a field alone.
        val again = set.act(Action.SetWorldDrama(politics = Politics.AI_ONLY))
        assertEquals(IncidentLevel.OFF, again.tunables.drama.incidents)
        assertEquals(DecodeResult.Ok(again, SaveCodec.CURRENT_VERSION), SaveCodec.decode(SaveCodec.encode(again)))
    }

    @Test
    fun aDoorLockIsBoughtAtTheHardwareStore() {
        val shopping = world().withPlayer { it.copy(cash = 5_000, clock = Clock.at(9, 0)) }
        assertEquals(1_200L, shopping.upgradePrice(Upgrade.DOOR_LOCK))
        assertFalse(shopping.p().owns(Upgrade.DOOR_LOCK))
        val bought = shopping.act(Action.BuyUpgrade(Upgrade.DOOR_LOCK))
        assertTrue(bought.p().doorLock)
        assertTrue(bought.p().owns(Upgrade.DOOR_LOCK))
        assertEquals(5_000 - 1_200L, bought.p().cash)
        assertEquals(-1_200L, bought.p().flowsToday[MoneyFlow.UPGRADES])
        assertNull(Upgrade.DOOR_LOCK.tool)
        assertEquals(Rejection.AlreadyOwned(Upgrade.DOOR_LOCK), bought.refused(Action.BuyUpgrade(Upgrade.DOOR_LOCK)))
        // An asset like the others: it counts in net worth and in the land tax's property.
        assertTrue(bought.netWorth("p1") > shopping.netWorth("p1") - 1_200)
        assertTrue(bought.propertyValue(bought.p()) > shopping.propertyValue(shopping.p()))
        val closed = shopping.withPlayer { it.copy(clock = Clock.at(22, 0)) }
        assertEquals(Rejection.HardwareStoreClosed, closed.refused(Action.BuyUpgrade(Upgrade.DOOR_LOCK)))
    }

    @Test
    fun aVersion51SaveLoadsWithTheDramaDefaults() {
        assertEquals(89, SaveCodec.CURRENT_VERSION)
        val state = GameState.newFarmer(1)
        val old = SaveCodec.encode(state)
            .replace(Regex("\"drama\":\\{[^}]*\\},?"), "")
            .replace("\"version\":${SaveCodec.CURRENT_VERSION}", "\"version\":51")
        val result = assertIs<DecodeResult.Ok>(SaveCodec.decode(old))
        assertEquals(51, result.fromVersion)
        assertEquals(DramaTunables(), result.state.tunables.drama)
        assertNull(result.state.p().sick)
        assertFalse(result.state.p().doorLock)
        assertEquals(state, result.state)
    }
}
