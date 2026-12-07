package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class JobsTest {
    private val GameState.player: Player get() = players.single()

    private fun GameState.withPlayer(change: (Player) -> Player) = copy(players = listOf(change(player)))

    private fun GameState.at(clock: Clock) = withPlayer { it.copy(clock = clock) }

    private fun GameState.act(action: Action): GameState {
        val outcome = reduce(this, action)
        assertNull(outcome.rejection, "$action")
        return outcome.state
    }

    private val anyone = GameState.new(seed = 1)

    @Test
    fun aPorterShiftAtFiveEndsAtNineCosts25StaminaAndPays375AtNight() {
        val state = anyone.act(Action.WorkShift(Job.PORTER))
        assertEquals(Clock.at(9, 0), state.player.clock)
        assertEquals(100 - 25, state.player.stamina)
        // The pay is due, then paid with the night's cash flows.
        assertEquals(1_500, state.player.cash)
        assertEquals(375, state.player.wagesDue)
        val night = state.act(Action.Sleep)
        assertEquals(1_500 + 375, night.player.cash)
        assertEquals(0, night.player.wagesDue)
        assertEquals(375, night.lastNight!!.players.single().flows[MoneyFlow.SALARY])
    }

    @Test
    fun theWorkerEarnsNineteenPercentMore() {
        val worker = GameState.newWorker(seed = 1)
        assertEquals(1_500, worker.player.cash)
        assertEquals(Role.WORKER, worker.player.role)
        // 375 x 1.19 = 446.25 (CTL-851: the perk 15 -> 19).
        assertEquals(446, worker.act(Action.WorkShift(Job.PORTER)).player.wagesDue)
    }

    @Test
    fun thePayTable() {
        val t = Balance.DEFAULT
        // The ticket's table: Labor 1 worker, Labor 4 worker, Labor 4 farmer, then at a wage index of 1.581.
        assertEquals(446, t.shiftPay(laborLevel = 1, role = Role.WORKER)) // CTL-851: the perk 15 -> 19
        assertEquals(637, t.shiftPay(laborLevel = 4, role = Role.WORKER)) // 535 x 1.19 = 636.65
        assertEquals(535, t.shiftPay(laborLevel = 4, role = Role.FARMER))
        assertEquals(1_007, t.shiftPay(laborLevel = 4, role = Role.WORKER, wageIndexPermille = 1_581)) // 1,006.54
        assertEquals(593, t.shiftPay(laborLevel = 1, role = Role.FARMER, wageIndexPermille = 1_581)) // 592.88
        // Only the foreman level raises the rate.
        assertEquals(listOf(375L, 375L, 375L, 535L, 535L), listOf(1, 2, 3, 4, 10).map { t.shiftPay(it, null) })
        // The mini-game bonus (0 until mini-games exist) adds its percent, never more than 20.
        assertEquals(450, t.copy(miniGameBonusPercent = 20).shiftPay(1, null))
        assertEquals(450, t.copy(miniGameBonusPercent = 50).shiftPay(1, null))
        // Rounded half up once, at the end: 375 x 1.19 x 1.05 = 468.6.
        assertEquals(469, t.copy(miniGameBonusPercent = 5).shiftPay(1, Role.WORKER))
    }

    @Test
    fun twoShiftsADayThenTheLimit() {
        val second = anyone.act(Action.WorkShift(Job.PORTER)).at(Clock.at(10, 0)).act(Action.WorkShift(Job.DELIVERY))
        assertEquals(2, second.player.shiftsToday)
        assertEquals(750, second.player.wagesDue)
        val third = second.at(Clock.at(14, 0))
        assertEquals(Rejection.ShiftLimitReached(2), reduce(third, Action.WorkShift(Job.CORNER_STORE)).rejection)
        // The next day, two more.
        val nextDay = third.act(Action.Sleep)
        assertEquals(0, nextDay.player.shiftsToday)
        assertEquals(1_500 + 750, nextDay.player.cash)
        val again = nextDay.act(Action.WorkShift(Job.PORTER)).at(Clock.at(10, 0)).act(Action.WorkShift(Job.DELIVERY))
        assertEquals(2, again.player.shiftsToday)
        // Two shifts fit a day's stamina: 25 each, 23 once the first day's shifts reached Labor 2 (Design Review B5).
        assertEquals(100 - 25 - 23, again.player.stamina)
    }

    @Test
    fun aWorkersFirstPermitCostsHalf() {
        val price = Balance.DEFAULT.livestock.livestockPermitPrice
        val worker = GameState.newWorker(seed = 1).withPlayer { it.copy(cash = 10_000) }
        val first = worker.act(Action.BuyPermit)
        assertEquals(10_000 - price / 2, first.player.cash)
        assertEquals(-price / 2, first.player.flowsToday[MoneyFlow.PERMITS]) // the flow is what was paid
        assertEquals(1, first.player.permitsBought)
        // A second permit (one exists today, so: a worker who already bought one) costs the full price.
        val again = worker.withPlayer { it.copy(permitsBought = 1) }.act(Action.BuyPermit)
        assertEquals(10_000 - price, again.player.cash)
        // A farmer pays full for both.
        val farmer = GameState.newFarmer(seed = 1).withPlayer { it.copy(cash = 10_000) }
        assertEquals(10_000 - price, farmer.act(Action.BuyPermit).player.cash)
        assertEquals(10_000 - price, farmer.withPlayer { it.copy(permitsBought = 1) }.act(Action.BuyPermit).player.cash)
        assertEquals(1_250, Balance.DEFAULT.permitPrice(worker.player, price))
    }

    @Test
    fun theWageIndexScalesPayAndOldSavesLoadAt1000() {
        val grown = anyone.copy(wageIndexPermille = 1_581)
        assertEquals(593, grown.act(Action.WorkShift(Job.PORTER)).player.wagesDue)
        val save = SaveCodec.encode(anyone)
        val old = save.replace(""""wageIndexPermille":1000,""", "")
        assertTrue("wageIndexPermille" !in old)
        val loaded = (SaveCodec.decode(old) as DecodeResult.Ok).state
        assertEquals(1_000, loaded.wageIndexPermille)
        assertEquals(
            anyone.act(Action.WorkShift(Job.PORTER)).player.wagesDue,
            loaded.act(Action.WorkShift(Job.PORTER)).player.wagesDue,
        )
    }

    @Test
    fun shiftsOnlyStartAtTheirStartTimes() {
        val early = anyone.at(Clock.at(8, 0))
        assertEquals(
            Outcome(early, Rejection.NotAStartTime(Job.CONSTRUCTION, Clock.at(8, 0))),
            reduce(early, Action.WorkShift(Job.CONSTRUCTION)),
        )
        assertTrue(reduce(anyone.at(Clock.at(16, 0)), Action.WorkShift(Job.DELIVERY)).accepted)
        assertEquals(
            Rejection.NotAStartTime(Job.DELIVERY, Clock.at(17, 0)),
            reduce(anyone.at(Clock.at(17, 0)), Action.WorkShift(Job.DELIVERY)).rejection,
        )
    }

    @Test
    fun everyStartTimeInTheTableWorksAndNothingElseDoes() {
        val table = mapOf(
            Job.PORTER to listOf(Clock.at(5, 0)),
            Job.CONSTRUCTION to listOf(Clock.at(7, 0), Clock.at(13, 0)),
            Job.DELIVERY to (10..16).map { Clock.at(it, 0) },
            Job.CORNER_STORE to listOf(Clock.at(8, 0), Clock.at(14, 0)),
        )
        val everyQuarter = (0..Clock.DAY_LENGTH step 15).map { Clock(it) }
        table.forEach { (job, starts) ->
            everyQuarter.forEach { clock ->
                val accepted = reduce(anyone.at(clock), Action.WorkShift(job)).accepted
                val allowed = clock in starts && clock.minutes + 240 <= Clock.DAY_LENGTH
                assertEquals(allowed, accepted, "$job at $clock")
            }
        }
    }

    @Test
    fun laborTwoCostsTenPercentLessStamina() {
        assertEquals(Cost(240, 25), Balance.DEFAULT.shiftCost(laborLevel = 1))
        assertEquals(Cost(240, 23), Balance.DEFAULT.shiftCost(laborLevel = 2)) // 22.5, rounded half up
    }

    @Test
    fun aShiftNeedsTheStaminaAndTheLastStaminaPassesOut() {
        val tired = anyone.withPlayer { it.copy(stamina = 20) }
        assertEquals(
            Rejection.NotEnoughStamina(needed = 25, available = 20),
            reduce(tired, Action.WorkShift(Job.PORTER)).rejection,
        )

        // Passing out ends the day; the shift is still paid with the night's cash flows.
        val spent = anyone.withPlayer { it.copy(stamina = 25) }.act(Action.WorkShift(Job.PORTER))
        assertEquals(1_500 + 375, spent.player.cash)
        assertTrue(spent.player.mustChooseWake)
    }

    @Test
    fun shiftPayClearsDebtFirst() {
        val owing = anyone.withPlayer { it.copy(cash = 0, debt = 100, unpaidRentDays = 3) }
        val state = owing.act(Action.WorkShift(Job.PORTER)).act(Action.Sleep)
        assertEquals(0, state.player.debt)
        assertEquals(275, state.player.cash)
    }

    @Test
    fun theActingPlayerWorksTheShift() {
        val two = anyone.copy(players = anyone.players + anyone.player.copy(id = "p2", name = "Second"))
        val state = reduce(two, PlayerAction("p2", Action.WorkShift(Job.PORTER))).state
        assertEquals(Clock.DAY_START, state.players.first { it.id == "p1" }.clock)
        assertEquals(Clock.at(9, 0), state.players.first { it.id == "p2" }.clock)
        assertEquals(375, state.players.first { it.id == "p2" }.wagesDue)
        assertEquals(0, state.players.first { it.id == "p1" }.wagesDue)
    }
}
