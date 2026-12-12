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

/**
 * CTL-965: fire in the engine: the chances (base, Dry, cooked, LOW, OFF, the quiet week, no counter, the extinguisher),
 * one incident a night, the stream rule, cooking refused while scorched, the stamina cap with a cold, RepairKitchen and
 * its refusals, and the save.
 */
class FireTest {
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

    private fun GameState.night(): GameState = act(Action.Sleep)

    private fun GameState.last(): PlayerNight = lastNight!!.players.single()

    private fun Player.withKitchen(): Player =
        copy(furniture = furniture.copy(placed = furniture.placed + Placement(KITCHEN_COUNTER, 3, 4)))

    /**
     * A calm farmer alone on [day] (day 20: Dry; 40: Rainy) at 09:00 with a kitchen counter placed (unless not
     * [kitchen]), an empty bag, and every incident chance 0 except [fire] (base, no Dry or cooked extra).
     */
    private fun world(day: Int = 40, fire: Int = 0, kitchen: Boolean = true): GameState = GameState.newFarmer(1).copy(
        date = GameDate(day),
        forecast = emptyList(),
        tunables = Balance.DEFAULT.copy(
            stormTenthsPerSeason = emptyMap(),
            rainChancePercent = Season.entries.associateWith { 0 },
            drama = DramaTunables(
                theftChancePercent = 0,
                sickChancePercent = 0,
                sickSkippedMealsPercent = 0,
                fireChancePercent = fire,
                fireDryPercent = 0,
                fireCookedPercent = 0,
            ),
        ),
    ).withPlayer {
        val p = it.copy(clock = Clock.at(9, 0), inventory = Inventory(), cash = 5_000)
        if (kitchen) p.withKitchen() else p
    }

    @Test
    fun theFireNumbers() {
        val d = Balance.DEFAULT.drama
        assertEquals(1, d.fireChancePercent)
        assertEquals(1, d.fireDryPercent)
        assertEquals(2, d.fireCookedPercent)
        assertEquals(800L, d.extinguisherPrice)
        assertEquals(10, d.scorchStamina)
        assertEquals(30, d.fireRepairMinutes)
        assertEquals(500L, d.fireRepairPesos)
        // No new top-level group: the slots left stay.
        assertEquals(0, Tunables.CONSTRUCTOR_SLOTS_LEFT) // CTL-980 took the last
    }

    @Test
    fun theChanceIsOneThenTwoInTheDryAndTwoMoreAfterCooking() {
        val t = Balance.DEFAULT
        val cook = world().p().withKitchen()
        assertEquals(1, t.incidentChances(cook, Season.RAINY, 40).fire)
        assertEquals(1, t.incidentChances(cook, Season.COOL, 40).fire)
        assertEquals(1, t.incidentChances(cook, Season.TYPHOON, 40).fire)
        assertEquals(2, t.incidentChances(cook, Season.DRY, 20).fire)
        // Cooked tonight's day: +2; cooked another day: nothing more.
        assertEquals(3, t.incidentChances(cook.copy(cookedOn = 40), Season.RAINY, 40).fire)
        assertEquals(4, t.incidentChances(cook.copy(cookedOn = 20), Season.DRY, 20).fire)
        assertEquals(1, t.incidentChances(cook.copy(cookedOn = 39), Season.RAINY, 40).fire)
    }

    @Test
    fun lowHalvesTheFireChanceAndOffGivesNone() {
        val cooked = world().p().copy(cookedOn = 20)
        val low = Balance.DEFAULT.copy(drama = DramaTunables(incidents = IncidentLevel.LOW))
        // Dry + cooked = 4, halved 2; Rainy base 1, halved 0.
        assertEquals(2, low.incidentChances(cooked, Season.DRY, 20).fire)
        assertEquals(0, low.incidentChances(cooked, Season.RAINY, 40).fire)
        val off = Balance.DEFAULT.copy(drama = DramaTunables(incidents = IncidentLevel.OFF))
        assertEquals(IncidentChances(0, 0, 0), off.incidentChances(cooked, Season.DRY, 20))
        // A world at OFF never burns, even at 100.
        val state = world(fire = 100).drama { it.copy(incidents = IncidentLevel.OFF) }.night()
        assertFalse(state.last().fire)
        assertNull(state.p().scorched)
    }

    @Test
    fun noCounterPlacedNoFire() {
        val t = Balance.DEFAULT
        val noCounter = world(kitchen = false).p()
        assertEquals(0, t.incidentChances(noCounter.copy(cookedOn = 20), Season.DRY, 20).fire)
        // One in the box doesn't count.
        val boxed = noCounter.copy(furniture = noCounter.furniture.copy(box = mapOf(KITCHEN_COUNTER to 1)))
        assertEquals(0, t.incidentChances(boxed, Season.DRY, 20).fire)
        assertFalse(world(fire = 100, kitchen = false).night().last().fire)
    }

    @Test
    fun anExtinguisherPreventsFire() {
        val t = Balance.DEFAULT
        val safe = world().p().copy(extinguisher = true, cookedOn = 20)
        assertEquals(0, t.incidentChances(safe, Season.DRY, 20).fire)
        val state = world(fire = 100).withPlayer { it.copy(extinguisher = true) }.night()
        assertFalse(state.last().fire)
        assertNull(state.p().scorched)
        // A scorched kitchen doesn't burn twice.
        assertEquals(0, t.incidentChances(world().p().copy(scorched = Scorch(10)), Season.DRY, 20).fire)
    }

    @Test
    fun theFirstSevenPlayDaysAreQuietAndNeighboursNeverBurn() {
        for (day in 1..7) assertFalse(world(day = day, fire = 100).night().last().fire, "play day $day")
        assertTrue(world(day = 8, fire = 100).night().last().fire)
        val solo = GameState.newSolo(seed = 1, role = Role.FARMER).copy(date = GameDate(40))
            .drama { it.copy(fireChancePercent = 100, theftChancePercent = 0, sickChancePercent = 0) }
        val withKitchens = solo.copy(players = solo.players.map { it.withKitchen() })
        val night = withKitchens.incidentsNight(GameDate(40))
        // Only the human burns; every AI neighbour with a counter stays unscorched.
        assertEquals(setOf(solo.players.single { it.human }.id), night.fires)
        assertTrue(night.state.players.filter { !it.human }.all { it.scorched == null })
    }

    @Test
    fun aFireScorchesTheKitchenWithANoticeAndTheNightSays() {
        val state = world(day = 40, fire = 100).night()
        assertTrue(state.last().fire)
        assertEquals(Scorch(since = 41), state.p().scorched)
        val notice = state.p().inbox.last { it.kind == NoticeKind.FIRE }
        assertEquals(NoticeFrom.VILLAGE_HALL, notice.from)
        assertEquals(emptyList(), notice.args)
        // Never cash, goods, tools or furniture: the same night without a fire ends with the same of each.
        val before = world(day = 40, fire = 100).withPlayer {
            it.copy(inventory = Inventory().add(ItemIds.RICE, 10, GameDate(40)))
        }
        val after = before.night()
        val calm = before.drama { it.copy(fireChancePercent = 0) }.night()
        assertTrue(after.last().fire)
        assertFalse(calm.last().fire)
        assertEquals(calm.p().inventory, after.p().inventory)
        assertEquals(calm.p().cash, after.p().cash)
        assertEquals(calm.p().tools, after.p().tools)
        assertEquals(calm.p().furniture, after.p().furniture)
        // It wakes with 10 less, and stays until repaired.
        assertEquals(Balance.MAX_STAMINA - 10, after.p().maxStamina(after.tunables))
        assertEquals(Balance.MAX_STAMINA - 10, after.p().stamina)
        val later = after.drama { it.copy(fireChancePercent = 0) }.night().night()
        assertEquals(Scorch(since = 41), later.p().scorched)
        assertEquals(Balance.MAX_STAMINA - 10, later.p().stamina)
    }

    @Test
    fun atMostOneIncidentANight() {
        // Theft first, then a cold, then a fire: with all three at 100 a thief comes, nothing else.
        val all = world(fire = 100).drama { it.copy(theftChancePercent = 100, sickChancePercent = 100) }
            .withPlayer { it.copy(inventory = Inventory().add(ItemIds.RICE, 10, GameDate(40))) }
        val robbed = all.night()
        assertNotNull(robbed.last().theft)
        assertFalse(robbed.last().fire)
        assertNull(robbed.p().scorched)
        // Nothing to steal: a cold, no fire.
        val cold = world(fire = 100).drama { it.copy(sickChancePercent = 100) }.night()
        assertNotNull(cold.last().sick)
        assertFalse(cold.last().fire)
    }

    @Test
    fun theRollIsTheIncidentStreamsOwn() {
        // Over many nights a fire happens exactly when the player's incident roll is below the fire chance, whatever
        // the game's shared stream holds.
        var fires = 0
        for (day in 8..60) {
            val base = world(day = day, fire = 30)
            val roll = SeededRandom(base.incidentSeed(day, "p1")).nextInt(0, 100)
            val a = base.night()
            val b = base.copy(rngState = base.rngState xor 0x5A5A_5A5A).night()
            assertEquals(roll < 30, a.last().fire, "day $day")
            assertEquals(a.last().fire, b.last().fire, "day $day")
            if (a.last().fire) fires++
        }
        assertTrue(fires in 1 until 53)
    }

    @Test
    fun cookingSetsCookedOnAndIsRefusedWhileScorched() {
        val kitchen = world(day = 40).withPlayer {
            it.copy(
                clock = Clock.at(12, 0),
                stamina = 80,
                inventory = Inventory().add(ItemIds.RICE, 1, GameDate(40)).add(ItemIds.EGG, 4, GameDate(40)),
            )
        }
        val cooked = kitchen.act(Action.Cook(ItemIds.FRIED_EGG_RICE, 1))
        assertEquals(40, cooked.p().cookedOn)
        val scorched = kitchen.withPlayer { it.copy(scorched = Scorch(40)) }
        assertEquals(Rejection.KitchenScorched, scorched.refused(Action.Cook(ItemIds.FRIED_EGG_RICE, 1)))
        assertEquals(Rejection.KitchenScorched, scorched.tunables.cookRefusal(scorched.p(), ItemIds.FRIED_EGG_RICE, 1))
        // Cooked on the day raises that night's chance by 2.
        val tonight = cooked.tunables.copy(drama = DramaTunables()).incidentChances(cooked.p(), Season.RAINY, 40)
        assertEquals(3, tonight.fire)
    }

    @Test
    fun aColdAndAScorchedKitchenTogetherNeverGoBelowTheFloor() {
        val t = Balance.DEFAULT
        val p = world().p()
        assertEquals(Balance.MAX_STAMINA - 10, p.copy(scorched = Scorch(1)).maxStamina(t))
        assertEquals(Balance.MAX_STAMINA - 30, p.copy(scorched = Scorch(1), sick = Sickness(1, 2)).maxStamina(t))
        val harsh = t.copy(drama = t.drama.copy(scorchStamina = 60, sickStamina = 60))
        assertEquals(10, p.copy(scorched = Scorch(1), sick = Sickness(1, 2)).maxStamina(harsh))
        assertEquals(10, p.copy(scorched = Scorch(1)).maxStamina(t.copy(drama = t.drama.copy(scorchStamina = 500))))
    }

    @Test
    fun repairingTheKitchenPaysAndClearsItAtOnce() {
        val scorched = world().withPlayer { it.copy(scorched = Scorch(40), stamina = 40) }
        assertEquals(500L, scorched.kitchenRepairPrice())
        val repaired = scorched.act(Action.RepairKitchen)
        val p = repaired.p()
        assertNull(p.scorched)
        assertEquals(5_000 - 500L, p.cash)
        assertEquals(-500L, p.flowsToday[MoneyFlow.REPAIRS])
        assertEquals(scorched.p().clock + 30, p.clock)
        // No stamina spent, none refilled; the max is back.
        assertEquals(40, p.stamina)
        assertEquals(Balance.MAX_STAMINA, p.maxStamina(repaired.tunables))
        // After inflation.
        val dear = scorched.copy(priceIndexPermille = 1_100)
        assertEquals(550L, dear.kitchenRepairPrice())
        assertEquals(5_000 - 550L, dear.act(Action.RepairKitchen).p().cash)
    }

    @Test
    fun repairingIsRefusedWhenNotScorchedClosedBrokeOrLate() {
        val well = world()
        assertEquals(Rejection.NotScorched, well.refused(Action.RepairKitchen))
        val scorched = well.withPlayer { it.copy(scorched = Scorch(40)) }
        val early = scorched.withPlayer { it.copy(clock = Clock.at(7, 0)) }
        assertEquals(Rejection.HardwareStoreClosed, early.refused(Action.RepairKitchen))
        // The errand must end by 18:00: 17:31 is too late for 30 minutes, 17:30 isn't.
        val closing = scorched.withPlayer { it.copy(clock = Clock.at(17, 31)) }
        assertEquals(Rejection.HardwareStoreClosed, closing.refused(Action.RepairKitchen))
        assertNull(scorched.withPlayer { it.copy(clock = Clock.at(17, 30)) }.refused(Action.RepairKitchen))
        val broke = scorched.withPlayer { it.copy(cash = 499) }
        assertEquals(Rejection.NotEnoughCash(needed = 500, available = 499), broke.refused(Action.RepairKitchen))
        // No debt in its place: the refusal changes nothing.
        assertEquals(broke, reduce(broke, Action.RepairKitchen).state)
        // Even with the store open to the day's end (a what-if), an errand past it is refused: the hours check comes
        // first, so the clock's TooLate never gets the chance.
        val lateStore = scorched.copy(tunables = scorched.tunables.copy(hardwareCloses = Clock(Clock.DAY_LENGTH)))
            .withPlayer { it.copy(clock = Clock(Clock.DAY_LENGTH - 10)) }
        assertEquals(Rejection.HardwareStoreClosed, lateStore.refused(Action.RepairKitchen))
    }

    @Test
    fun anExtinguisherIsBoughtAtTheHardwareStore() {
        val shopping = world()
        assertEquals(800L, shopping.upgradePrice(Upgrade.FIRE_EXTINGUISHER))
        assertEquals(880L, shopping.copy(priceIndexPermille = 1_100).upgradePrice(Upgrade.FIRE_EXTINGUISHER))
        assertFalse(shopping.p().owns(Upgrade.FIRE_EXTINGUISHER))
        val bought = shopping.act(Action.BuyUpgrade(Upgrade.FIRE_EXTINGUISHER))
        assertTrue(bought.p().extinguisher)
        assertTrue(bought.p().owns(Upgrade.FIRE_EXTINGUISHER))
        assertEquals(5_000 - 800L, bought.p().cash)
        assertEquals(-800L, bought.p().flowsToday[MoneyFlow.UPGRADES])
        assertNull(Upgrade.FIRE_EXTINGUISHER.tool)
        assertEquals(
            Rejection.AlreadyOwned(Upgrade.FIRE_EXTINGUISHER),
            bought.refused(Action.BuyUpgrade(Upgrade.FIRE_EXTINGUISHER)),
        )
        // An asset: property and net worth; never lost to a fire.
        assertEquals(shopping.propertyValue(shopping.p()) + 800, bought.propertyValue(bought.p()))
        assertTrue(bought.netWorth("p1") > shopping.netWorth("p1") - 800)
        val night = bought.drama { it.copy(fireChancePercent = 100) }.night()
        assertTrue(night.p().extinguisher)
    }

    @Test
    fun scorchedStateSurvivesASave() {
        val state = world().withPlayer { it.copy(scorched = Scorch(41), extinguisher = true, cookedOn = 40) }
        assertEquals(DecodeResult.Ok(state, SaveCodec.CURRENT_VERSION), SaveCodec.decode(SaveCodec.encode(state)))
    }

    @Test
    fun aVersion55SaveLoadsWithTheFireDefaults() {
        assertEquals(88, SaveCodec.CURRENT_VERSION)
        val state = GameState.newFarmer(1)
        val old = SaveCodec.encode(state)
            .replace(Regex(",\"fireChancePercent\":\\d+,\"fireDryPercent\":\\d+,\"fireCookedPercent\":\\d+"), "")
            .replace(Regex(",\"extinguisherPrice\":\\d+,\"scorchStamina\":\\d+"), "")
            .replace(Regex(",\"fireRepairMinutes\":\\d+,\"fireRepairPesos\":\\d+"), "")
            .replace(Regex(",\"extinguisher\":false,\"scorched\":null,\"cookedOn\":null"), "")
            .replace("\"version\":${SaveCodec.CURRENT_VERSION}", "\"version\":55")
        assertFalse(old.contains("fireChancePercent"))
        assertFalse(old.contains("scorched"))
        val result = assertIs<DecodeResult.Ok>(SaveCodec.decode(old))
        assertEquals(55, result.fromVersion)
        assertEquals(DramaTunables(), result.state.tunables.drama)
        assertNull(result.state.p().scorched)
        assertFalse(result.state.p().extinguisher)
        assertNull(result.state.p().cookedOn)
        assertEquals(state, result.state)
    }
}
