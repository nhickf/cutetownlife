package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.FurnitureKind.KITCHEN_COUNTER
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
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

/**
 * CTL-1032: the Town's services. The barber shop is a town job (refused below Town, a side job at Town, never seen by
 * the brains); from Town the police halve the night's theft chance and the firefighters the kitchen fire's (rounded
 * down, after LOW's halving), a Watch patrol still stopping thefts outright; save 91.
 */
class TownServicesTest {
    private fun GameState.p(id: String = "p1"): Player = players.first { it.id == id }

    private fun GameState.withPlayer(id: String = "p1", change: (Player) -> Player) =
        copy(players = players.map { if (it.id == id) change(it) else it })

    private fun GameState.at(clock: Clock) = withPlayer { it.copy(clock = clock) }

    private fun GameState.act(action: Action): GameState {
        val outcome = reduce(this, PlayerAction("p1", action))
        assertNull(outcome.rejection, "$action")
        return outcome.state
    }

    private fun GameState.refused(action: Action): Rejection? = reduce(this, PlayerAction("p1", action)).rejection

    /** A calm farmer alone on [day] at 09:00 with 10 kg of rice in the bag and a theft chance of [theft] percent. */
    private fun world(day: Int = 40, theft: Int = 0, level: TownLevel = TownLevel.VILLAGE): GameState =
        GameState.newFarmer(1).copy(
            date = GameDate(day),
            forecast = emptyList(),
            townLevel = level,
            tunables = Balance.DEFAULT.copy(
                stormTenthsPerSeason = emptyMap(),
                rainChancePercent = Season.entries.associateWith { 0 },
                drama = DramaTunables(
                    theftChancePercent = theft,
                    sickChancePercent = 0,
                    sickSkippedMealsPercent = 0,
                    fireChancePercent = 0,
                    fireDryPercent = 0,
                    fireCookedPercent = 0,
                ),
            ),
        ).withPlayer {
            it.copy(clock = Clock.at(9, 0), inventory = Inventory().add(ItemIds.RICE, 10L, GameDate(day)))
        }

    /** A player holding goods, with a kitchen counter placed. */
    private fun robbable(): Player = world().p().let {
        it.copy(furniture = it.furniture.copy(placed = it.furniture.placed + Placement(KITCHEN_COUNTER, 3, 4)))
    }

    @Test
    fun theNumbers() {
        val town = Balance.DEFAULT.government.town
        assertEquals(50, town.policeTheftPercent)
        assertEquals(50, town.firefighterFirePercent)
        assertEquals(listOf(Clock.at(9, 0), Clock.at(14, 0)), town.townJobStarts[Job.BARBER_SHOP])
        assertEquals(TownLevel.TOWN, Job.BARBER_SHOP.townLevel)
    }

    @Test
    fun theBarberShopOpensAtTown() {
        val village = world()
        assertEquals(Rejection.JobNotOpen(TownLevel.TOWN), village.refused(Action.WorkShift(Job.BARBER_SHOP)))
        assertEquals(
            Rejection.JobNotOpen(TownLevel.TOWN),
            village.at(Clock.at(14, 0)).refused(Action.WorkShift(Job.BARBER_SHOP)),
        )
        val town = world(level = TownLevel.TOWN)
        val worked = town.act(Action.WorkShift(Job.BARBER_SHOP))
        val t = town.tunables
        val labor = town.p().level(Skill.LABOR)
        // The side jobs' pay and cost (the corner store's: every side job pays and costs the same).
        val pay = t.shiftPay(labor, town.p().role, town.wageIndexPermille)
        assertEquals(pay, worked.p().wagesDue)
        assertEquals(1, worked.p().shiftsToday)
        assertEquals(Clock.at(9, 0) + t.shiftCost(labor).minutes, worked.p().clock)
        assertEquals(town.p().stamina - t.shiftCost(labor).stamina, worked.p().stamina)
        val corner = town.at(Clock.at(8, 0)).act(Action.WorkShift(Job.CORNER_STORE))
        assertEquals(corner.p().wagesDue, worked.p().wagesDue)
        assertEquals(town.p().stamina - corner.p().stamina, town.p().stamina - worked.p().stamina)
        // Only at 09:00 or 14:00.
        assertIs<Rejection.NotAStartTime>(town.at(Clock.at(10, 0)).refused(Action.WorkShift(Job.BARBER_SHOP)))
        assertNull(town.at(Clock.at(14, 0)).refused(Action.WorkShift(Job.BARBER_SHOP)))
        // A City has it too.
        assertNull(world(level = TownLevel.CITY).refused(Action.WorkShift(Job.BARBER_SHOP)))
    }

    @Test
    fun theBrainsNeverSeeTheBarberShop() {
        assertFalse(Job.BARBER_SHOP in Balance.DEFAULT.shiftStarts)
        assertEquals(listOf(Clock.at(9, 0), Clock.at(14, 0)), Balance.DEFAULT.startsOf(Job.BARBER_SHOP))
    }

    @Test
    fun thePoliceAndFirefightersHalveTheChancesFromTown() {
        val t = Balance.DEFAULT
        val player = robbable().copy(cookedOn = 20, mealsToday = 1)
        // A Village: theft 4, a Dry cooked night's fire 1 + 1 + 2 = 4.
        assertEquals(IncidentChances(4, 0, 4), t.incidentChances(player, Season.DRY, 20, townLevel = TownLevel.VILLAGE))
        assertEquals(t.incidentChances(player, Season.DRY, 20), t.incidentChances(player, Season.DRY, 20))
        // A Town and a City: both halved; the cold untouched.
        assertEquals(IncidentChances(2, 0, 2), t.incidentChances(player, Season.DRY, 20, townLevel = TownLevel.TOWN))
        assertEquals(IncidentChances(2, 0, 2), t.incidentChances(player, Season.DRY, 20, townLevel = TownLevel.CITY))
        val hungry = player.copy(mealsToday = 0)
        assertEquals(
            t.incidentChances(hungry, Season.RAINY, 40).sick,
            t.incidentChances(hungry, Season.RAINY, 40, townLevel = TownLevel.TOWN).sick,
        )
        // Rounded down: a Rainy night's fire chance of 1 is 0 in a Town.
        assertEquals(1, t.incidentChances(player, Season.RAINY, 40).fire)
        assertEquals(0, t.incidentChances(player, Season.RAINY, 40, townLevel = TownLevel.TOWN).fire)
    }

    @Test
    fun lowAndTownTogether() {
        val low = Balance.DEFAULT.copy(drama = DramaTunables(incidents = IncidentLevel.LOW))
        val player = robbable().copy(cookedOn = 20, mealsToday = 1)
        // LOW halves first (4 -> 2), then the Town (2 -> 1).
        assertEquals(IncidentChances(2, 0, 2), low.incidentChances(player, Season.DRY, 20))
        assertEquals(IncidentChances(1, 0, 1), low.incidentChances(player, Season.DRY, 20, townLevel = TownLevel.TOWN))
        // OFF stays 0.
        val off = Balance.DEFAULT.copy(drama = DramaTunables(incidents = IncidentLevel.OFF))
        assertEquals(IncidentChances(0, 0, 0), off.incidentChances(player, Season.DRY, 20, townLevel = TownLevel.TOWN))
        // The numbers are tunables: at 100 the Town changes nothing.
        val full = Balance.DEFAULT.let {
            it.copy(
                government = it.government.copy(
                    town = it.government.town.copy(policeTheftPercent = 100, firefighterFirePercent = 100),
                ),
            )
        }
        assertEquals(IncidentChances(4, 0, 4), full.incidentChances(player, Season.DRY, 20, townLevel = TownLevel.TOWN))
    }

    @Test
    fun aTownNightRobsLessAndTheWatchStillStopsIt() {
        // With a theft chance of 100 every Village night past the quiet week is a theft; a Town's 50 robs on some.
        val days = 10..60
        val village = days.count { world(it, theft = 100).act(Action.Sleep).lastNight!!.players.single().theft != null }
        assertEquals(days.count(), village)
        val robbed = days.filter {
            world(it, theft = 100, level = TownLevel.TOWN).act(Action.Sleep).lastNight!!.players.single().theft != null
        }
        assertTrue(robbed.isNotEmpty() && robbed.size < days.count(), "$robbed")
        // Each robbed night's roll is below 50.
        robbed.forEach { day ->
            val roll = SeededRandom(world(day).incidentSeed(day, "p1")).nextInt(0, 100)
            assertTrue(roll < 50, "day $day roll $roll")
        }
        // A Watch patrol worked today keeps every thief away, in a Town as in a Village.
        val day = robbed.first()
        val watched = world(day, theft = 100, level = TownLevel.TOWN).copy(onDuty = mapOf(Post.WATCH to day))
        assertNull(watched.act(Action.Sleep).lastNight!!.players.single().theft)
    }

    @Test
    fun aVersion90SaveGetsTheBarberShop() {
        val played = world(level = TownLevel.TOWN)
        assertEquals(DecodeResult.Ok(played, SaveCodec.CURRENT_VERSION), SaveCodec.decode(SaveCodec.encode(played)))
        assertEquals(91, SaveCodec.CURRENT_VERSION)
        val root = Json.parseToJsonElement(SaveCodec.encode(played)).jsonObject
        val state = root.getValue("state").jsonObject
        val tunables = state.getValue("tunables").jsonObject
        val government = tunables.getValue("government").jsonObject
        val town = government.getValue("town").jsonObject
        // A version 90 save: no barber shop, no police or firefighter numbers; a moved restaurant start kept.
        val starts = JsonObject(
            mapOf(
                "RESTAURANT" to JsonArray(listOf(JsonPrimitive(Clock.at(12, 0).minutes))),
                "REPAIR_SHOP" to JsonArray(listOf(JsonPrimitive(Clock.at(8, 0).minutes))),
            ),
        )
        val oldTown = JsonObject(
            town - "policeTheftPercent" - "firefighterFirePercent" + ("townJobStarts" to starts),
        )
        val old = JsonObject(
            state + (
                "tunables" to JsonObject(
                    tunables + ("government" to JsonObject(government + ("town" to oldTown))),
                )
                ),
        )
        val v90 = JsonObject(root + ("version" to JsonPrimitive(90)) + ("state" to old))
        val loaded = assertIs<DecodeResult.Ok>(SaveCodec.decode(v90.toString()))
        assertEquals(90, loaded.fromVersion)
        val loadedTown = loaded.state.tunables.government.town
        assertEquals(listOf(Clock.at(12, 0)), loadedTown.townJobStarts[Job.RESTAURANT])
        assertEquals(listOf(Clock.at(8, 0)), loadedTown.townJobStarts[Job.REPAIR_SHOP])
        assertEquals(listOf(Clock.at(9, 0), Clock.at(14, 0)), loadedTown.townJobStarts[Job.BARBER_SHOP])
        assertEquals(50, loadedTown.policeTheftPercent)
        assertEquals(50, loadedTown.firefighterFirePercent)
        // Worked after loading.
        assertNotNull(loaded.state.at(Clock.at(9, 0)).act(Action.WorkShift(Job.BARBER_SHOP)).p().wagesDue)
    }
}
