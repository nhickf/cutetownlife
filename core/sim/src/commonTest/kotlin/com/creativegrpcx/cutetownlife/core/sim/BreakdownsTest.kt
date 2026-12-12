package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** CTL-1005: wear, breakdowns at night, the Hardware Store's repairs, the mechanic, and typhoons on vehicles. */
class BreakdownsTest {
    private val GameState.player: Player get() = players.single()

    private fun GameState.withPlayer(change: (Player) -> Player) = copy(players = listOf(change(player)))

    private fun GameState.act(action: Action): GameState {
        val outcome = reduce(this, action)
        assertNull(outcome.rejection, "$action")
        return outcome.state
    }

    private fun GameState.refused(action: Action): Rejection? = reduce(this, action).rejection

    private val GameState.night: PlayerNight get() = assertNotNull(lastNight).players.single()

    private fun GameState.noStorms() = copy(tunables = tunables.copy(stormTenthsPerSeason = emptyMap()))

    private val start = GameState.newFarmer(seed = 1).noStorms()
        .withPlayer { it.copy(clock = Clock.at(9, 0), cash = 30_000, license = License(sinceDay = 1)) }

    private fun GameState.owning(kind: VehicleKind, condition: Int = 100, broken: Boolean = false) =
        withPlayer { it.copy(vehicles = it.vehicles + (kind to Vehicle(kind, condition = condition, broken = broken))) }

    /** Every vehicle under 50 that was ridden breaks down: 1,000‰ a point. */
    private fun GameState.certainBreakdowns() =
        copy(tunables = tunables.withVehicles { it.copy(breakdownPermillePerPoint = 1_000) })

    private fun GameState.rideAndSleep(kind: VehicleKind) = act(Action.RideVehicle(kind)).act(Action.Sleep)

    private fun xpForLevel(level: Int): Long = Balance.XP_FOR_LEVEL[level - 1] * 1_000

    @Test
    fun theNumbers() {
        val v = VehicleTunables()
        assertEquals(50, v.breakdownBelow)
        assertEquals(5, v.breakdownPermillePerPoint)
        assertEquals(5, v.breakdownLaborPermillePerLevel)
        assertEquals(120L, v.motorPartsPesos)
        assertEquals(150L, v.motorLabourPesos)
        assertEquals(250L, v.mechanicPesos)
        assertEquals(30, v.mechanicMinutes)
        assertEquals(Clock.at(6, 0), v.mechanicOpens)
        assertEquals(Clock.at(20, 0), v.mechanicCloses)
        assertEquals(20, v.typhoonDamage)
        assertEquals(35, v.superTyphoonDamage)
        assertEquals(1, v.carportHouseLevel)
    }

    @Test
    fun eachKindWearsByItsRowTheNightAfterARiddenDay() {
        val wear = mapOf(
            VehicleKind.KARITON to 1,
            VehicleKind.BICYCLE to 2,
            VehicleKind.MOTORCYCLE to 3,
            VehicleKind.TRICYCLE to 3,
        )
        wear.forEach { (kind, points) ->
            val ridden = start.owning(kind, condition = 80).rideAndSleep(kind)
            assertEquals(80 - points, ridden.player.vehicles.getValue(kind).condition, "$kind")
            val parked = start.owning(kind, condition = 80).act(Action.Sleep)
            assertEquals(80, parked.player.vehicles.getValue(kind).condition, "$kind parked")
        }
        // Never below 0.
        assertEquals(
            0,
            start.owning(VehicleKind.MOTORCYCLE, condition = 2).rideAndSleep(VehicleKind.MOTORCYCLE)
                .player.vehicles.getValue(VehicleKind.MOTORCYCLE).condition,
        )
    }

    @Test
    fun theChanceCurveAndTheLaborReduction() {
        val t = Balance.DEFAULT
        val newcomer = start.player
        assertEquals(1, newcomer.level(Skill.LABOR))
        assertEquals(0, t.breakdownPermille(newcomer, 50))
        assertEquals(0, t.breakdownPermille(newcomer, 80))
        assertEquals(5, t.breakdownPermille(newcomer, 49))
        assertEquals(60, t.breakdownPermille(newcomer, 38), "38 → 6%")
        assertEquals(200, t.breakdownPermille(newcomer, 10), "10 → 20%")
        assertEquals(250, t.breakdownPermille(newcomer, 0))
        // Labor 5: four levels past 1, 2% off.
        val labor5 = newcomer.copy(skillMilliXp = mapOf(Skill.LABOR to xpForLevel(5)))
        assertEquals(5, labor5.level(Skill.LABOR))
        assertEquals(40, t.breakdownPermille(labor5, 38))
        assertEquals(180, t.breakdownPermille(labor5, 10))
        // Never below 0.
        val labor10 = newcomer.copy(skillMilliXp = mapOf(Skill.LABOR to xpForLevel(10)))
        assertEquals(0, t.breakdownPermille(labor10, 48))
    }

    @Test
    fun noRollAt50OrAbove() {
        // 52 less the bicycle's wear is 50: safe even when every roll would break it.
        val safe = start.certainBreakdowns().owning(
            VehicleKind.BICYCLE,
            condition = 52,
        ).rideAndSleep(VehicleKind.BICYCLE)
        assertFalse(safe.player.vehicles.getValue(VehicleKind.BICYCLE).broken)
        assertTrue(safe.night.vehiclesBroke.isEmpty())
        // 51 less 2 is 49: it rolls.
        val worn = start.certainBreakdowns().owning(
            VehicleKind.BICYCLE,
            condition = 51,
        ).rideAndSleep(VehicleKind.BICYCLE)
        assertTrue(worn.player.vehicles.getValue(VehicleKind.BICYCLE).broken)
    }

    @Test
    fun onlyARiddenDayRolls() {
        val parked = start.certainBreakdowns().owning(VehicleKind.BICYCLE, condition = 10).act(Action.Sleep)
        assertFalse(parked.player.vehicles.getValue(VehicleKind.BICYCLE).broken)
    }

    @Test
    fun theRollsFollowTheChanceOnFixedSeeds() {
        val state = start.owning(VehicleKind.MOTORCYCLE, condition = 38)
        fun breakdowns(at: GameState, condition: Int): Int = (1..2_000).count { day ->
            val player = at.player.copy(
                vehicles = mapOf(VehicleKind.MOTORCYCLE to Vehicle(VehicleKind.MOTORCYCLE, condition, riddenOn = day)),
            )
            at.vehicleBreakdowns(player, day).second.isNotEmpty()
        }
        val at38 = breakdowns(state, 38)
        assertTrue(at38 in 90..150, "about 6% of 2,000 nights: $at38")
        val at10 = breakdowns(state, 10)
        assertTrue(at10 in 340..460, "about 20% of 2,000 nights: $at10")
        // Labor 10 takes 4.5% off: 38 → 1.5%.
        val skilled = state.withPlayer { it.copy(skillMilliXp = mapOf(Skill.LABOR to xpForLevel(10))) }
        val skilledAt38 = breakdowns(skilled, 38)
        assertTrue(skilledAt38 in 15..50, "about 1.5% of 2,000 nights: $skilledAt38")
        // The same seed, the same night, the same answer.
        assertEquals(at38, breakdowns(state, 38))
    }

    @Test
    fun aBreakdownIsANoticeAndRefusesRiding() {
        val broke = start.certainBreakdowns().owning(VehicleKind.MOTORCYCLE, condition = 40)
            .rideAndSleep(VehicleKind.MOTORCYCLE)
        val moto = broke.player.vehicles.getValue(VehicleKind.MOTORCYCLE)
        assertTrue(moto.broken)
        assertEquals(37, moto.condition)
        assertEquals(listOf(VehicleKind.MOTORCYCLE), broke.night.vehiclesBroke)
        val notice = broke.player.inbox.single { it.kind == NoticeKind.VEHICLE_BROKE }
        assertEquals(NoticeFrom.VILLAGE_HALL, notice.from)
        assertEquals(listOf("MOTORCYCLE", "37"), notice.args)
        assertEquals(broke.date.day, notice.day)
        assertEquals(
            Rejection.Broken(VehicleKind.MOTORCYCLE),
            broke.refused(Action.RideVehicle(VehicleKind.MOTORCYCLE)),
        )
        assertEquals(0 to Rejection.Broken(VehicleKind.MOTORCYCLE), broke.tripBy(broke.player, VehicleKind.MOTORCYCLE))
        // A broken vehicle doesn't roll again (no second notice).
        val parked = broke.withPlayer { it.copy(clock = Clock.at(9, 0)) }.act(Action.Sleep)
        assertTrue(parked.night.vehiclesBroke.isEmpty())
    }

    @Test
    fun aLeasedTricycleNeverBreaksDown() {
        val leased = start.certainBreakdowns().act(Action.LeaseTricycle()).withPlayer {
            val trike = it.vehicles.getValue(VehicleKind.TRICYCLE).copy(condition = 10)
            it.copy(vehicles = it.vehicles + (VehicleKind.TRICYCLE to trike))
        }.rideAndSleep(VehicleKind.TRICYCLE)
        val trike = leased.player.vehicles.getValue(VehicleKind.TRICYCLE)
        assertFalse(trike.broken)
        assertEquals(100, trike.condition)
    }

    @Test
    fun theHardwareStoresRepairs() {
        assertEquals(60L, start.vehicleRepairPrice(VehicleKind.KARITON), "10% of ₱600")
        assertEquals(120L, start.vehicleRepairPrice(VehicleKind.BICYCLE), "10% of ₱1,200")
        assertEquals(270L, start.vehicleRepairPrice(VehicleKind.MOTORCYCLE), "parts ₱120 + labour ₱150")
        assertEquals(270L, start.vehicleRepairPrice(VehicleKind.TRICYCLE))
        val broken = start.owning(VehicleKind.MOTORCYCLE, condition = 37, broken = true)
        val fixed = broken.act(Action.RepairVehicle(VehicleKind.MOTORCYCLE))
        assertEquals(Vehicle(VehicleKind.MOTORCYCLE), fixed.player.vehicles.getValue(VehicleKind.MOTORCYCLE))
        assertEquals(30_000 - 270L, fixed.player.cash)
        assertEquals(-270L, fixed.player.flowsToday[MoneyFlow.REPAIRS])
        assertEquals(Rejection.NotWorn, fixed.refused(Action.RepairVehicle(VehicleKind.MOTORCYCLE)))
        // Broken at 100 (a what-if) still repairs.
        assertNull(start.owning(VehicleKind.BICYCLE, broken = true).refused(Action.RepairVehicle(VehicleKind.BICYCLE)))
    }

    @Test
    fun theMechanicComesOutForABreakdown() {
        assertEquals(370L, start.mechanicPrice(VehicleKind.MOTORCYCLE), "₱250 + the parts ₱120")
        assertEquals(370L, start.mechanicPrice(VehicleKind.BICYCLE), "₱250 + the bicycle's repair ₱120")
        assertEquals(310L, start.mechanicPrice(VehicleKind.KARITON))
        val broken = start.owning(VehicleKind.MOTORCYCLE, condition = 37, broken = true)
        val stamina = broken.player.stamina
        val fixed = broken.act(Action.CallMechanic(VehicleKind.MOTORCYCLE))
        assertEquals(Vehicle(VehicleKind.MOTORCYCLE), fixed.player.vehicles.getValue(VehicleKind.MOTORCYCLE))
        assertEquals(30_000 - 370L, fixed.player.cash)
        assertEquals(-370L, fixed.player.flowsToday[MoneyFlow.REPAIRS])
        assertEquals(Clock.at(9, 30), fixed.player.clock)
        assertEquals(stamina, fixed.player.stamina)
        // Only for a breakdown, only one the player has.
        assertEquals(
            Rejection.NotBroken(VehicleKind.MOTORCYCLE),
            fixed.refused(Action.CallMechanic(VehicleKind.MOTORCYCLE)),
        )
        assertEquals(Rejection.NoVehicle, start.refused(Action.CallMechanic(VehicleKind.BICYCLE)))
        // Not in the cave.
        val inCave = broken.withPlayer { it.copy(mining = it.mining.copy(atQuarry = true, floor = 3)) }
        assertEquals(Rejection.InCave, inCave.refused(Action.CallMechanic(VehicleKind.MOTORCYCLE)))
        // Not enough cash.
        val poor = broken.withPlayer { it.copy(cash = 100) }
        assertEquals(Rejection.NotEnoughCash(370, 100), poor.refused(Action.CallMechanic(VehicleKind.MOTORCYCLE)))
    }

    @Test
    fun theMechanicsHours() {
        val broken = start.owning(VehicleKind.BICYCLE, condition = 20, broken = true)
        val closed = Rejection.MechanicClosed(Clock.at(6, 0), Clock.at(20, 0))
        fun at(clock: Clock) =
            broken.withPlayer { it.copy(clock = clock) }.refused(Action.CallMechanic(VehicleKind.BICYCLE))
        assertEquals(closed, at(Clock.at(5, 59)))
        assertNull(at(Clock.at(6, 0)))
        assertNull(at(Clock.at(19, 30)), "the wait ends at 20:00")
        assertEquals(closed, at(Clock.at(19, 31)))
        assertEquals(closed, at(Clock.at(22, 0)))
    }

    private fun stormTomorrow(strength: StormStrength, houseLevel: Int = 0): GameState = start
        .copy(
            storms = listOf(
                Storm(strength, landsOn = start.date.next(), announcedOn = start.date, cropLossPercent = 40),
            ),
        )
        .owning(VehicleKind.BICYCLE)
        .owning(VehicleKind.KARITON, condition = 10)
        .withPlayer { it.copy(houseUpgrade1 = houseLevel >= 1) }

    @Test
    fun aTyphoonDamagesVehiclesInTheOpen() {
        val hit = stormTomorrow(StormStrength.TYPHOON).act(Action.Sleep)
        assertEquals(StormStrength.TYPHOON, hit.stormToday?.strength)
        assertEquals(80, hit.player.vehicles.getValue(VehicleKind.BICYCLE).condition)
        assertEquals(0, hit.player.vehicles.getValue(VehicleKind.KARITON).condition, "never below 0")
        assertEquals(mapOf(VehicleKind.BICYCLE to 20, VehicleKind.KARITON to 10), hit.night.vehicleDamage)
        assertEquals(setOf(VehicleKind.BICYCLE, VehicleKind.KARITON), hit.player.vehicles.keys, "never a lost vehicle")
        assertFalse(hit.player.vehicles.values.any { it.broken })

        val superHit = stormTomorrow(StormStrength.SUPER_TYPHOON).act(Action.Sleep)
        assertEquals(65, superHit.player.vehicles.getValue(VehicleKind.BICYCLE).condition)
        assertEquals(mapOf(VehicleKind.BICYCLE to 35, VehicleKind.KARITON to 10), superHit.night.vehicleDamage)

        val storm = stormTomorrow(StormStrength.STORM).act(Action.Sleep)
        assertEquals(100, storm.player.vehicles.getValue(VehicleKind.BICYCLE).condition, "a storm isn't a typhoon")
        assertTrue(storm.night.vehicleDamage.isEmpty())
    }

    @Test
    fun theCarportOfHouseUpgrade1CoversEveryVehicle() {
        val covered = stormTomorrow(StormStrength.SUPER_TYPHOON, houseLevel = 1).act(Action.Sleep)
        assertEquals(100, covered.player.vehicles.getValue(VehicleKind.BICYCLE).condition)
        assertEquals(10, covered.player.vehicles.getValue(VehicleKind.KARITON).condition)
        assertTrue(covered.night.vehicleDamage.isEmpty())
        assertTrue(Balance.DEFAULT.hasCarport(covered.player))
        assertFalse(Balance.DEFAULT.hasCarport(start.player))
    }

    @Test
    fun aLeasedTricycleTakesNoStormDamage() {
        val leased = start.act(Action.LeaseTricycle())
            .copy(storms = listOf(Storm(StormStrength.TYPHOON, start.date.next(), start.date, cropLossPercent = 40)))
            .act(Action.Sleep)
        assertEquals(100, leased.player.vehicles.getValue(VehicleKind.TRICYCLE).condition)
        assertTrue(leased.night.vehicleDamage.isEmpty())
    }

    @Test
    fun ownersHearOnTheTyphoonsEve() {
        val landsOn = GameDate(start.date.day + 2)
        fun warned(strength: StormStrength, houseLevel: Int = 0, owner: Boolean = true): List<Notice> {
            val base = if (owner) start.owning(VehicleKind.BICYCLE) else start
            return base.withPlayer { it.copy(houseUpgrade1 = houseLevel >= 1) }
                .copy(storms = listOf(Storm(strength, landsOn, announcedOn = GameDate(1), cropLossPercent = 40)))
                .act(Action.Sleep).player.inbox.filter { it.kind == NoticeKind.VEHICLE_STORM }
        }
        val notice = warned(StormStrength.TYPHOON).single()
        assertEquals(NoticeFrom.VILLAGE_HALL, notice.from)
        assertEquals(listOf("TYPHOON", "false"), notice.args)
        assertEquals(listOf("SUPER_TYPHOON", "true"), warned(StormStrength.SUPER_TYPHOON, houseLevel = 1).single().args)
        assertTrue(warned(StormStrength.STORM).isEmpty(), "a storm isn't a typhoon")
        assertTrue(warned(StormStrength.TYPHOON, owner = false).isEmpty(), "only vehicle owners")
        // Only on the eve: not two nights before.
        val early = start.owning(VehicleKind.BICYCLE)
            .copy(storms = listOf(Storm(StormStrength.TYPHOON, GameDate(start.date.day + 3), GameDate(1), 40)))
            .act(Action.Sleep)
        assertTrue(early.player.inbox.none { it.kind == NoticeKind.VEHICLE_STORM })
    }

    @Test
    fun theMigrationAndARoundTrip() {
        val state = start.owning(VehicleKind.MOTORCYCLE, condition = 37, broken = true)
        val again = assertIs<DecodeResult.Ok>(SaveCodec.decode(SaveCodec.encode(state))).state
        assertEquals(state, again)
        assertEquals(85, SaveCodec.CURRENT_VERSION)
        // A version 73 save: no broken field, the new numbers missing; they load at their defaults.
        val owned = start.owning(VehicleKind.BICYCLE, condition = 40)
        val v73 = SaveCodec.encode(owned)
            .replace("\"version\":${SaveCodec.CURRENT_VERSION}", "\"version\":73")
            .replace(",\"broken\":false", "")
        assertFalse("\"broken\"" in v73)
        val loaded = assertIs<DecodeResult.Ok>(SaveCodec.decode(v73))
        assertEquals(73, loaded.fromVersion)
        assertEquals(owned, loaded.state)
    }
}
