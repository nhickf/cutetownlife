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
    fun aPorterShiftAtFiveEndsAtNineCosts25StaminaAndPays350() {
        val state = anyone.act(Action.WorkShift(Job.PORTER))
        assertEquals(Clock.at(9, 0), state.player.clock)
        assertEquals(100 - 25, state.player.stamina)
        assertEquals(1_500 + 350, state.player.cash)
    }

    @Test
    fun theWorkerEarnsFifteenPercentMore() {
        val worker = GameState.newWorker(seed = 1)
        assertEquals(1_500, worker.player.cash)
        assertEquals(Role.WORKER, worker.player.role)
        assertEquals(1_500 + 403, worker.act(Action.WorkShift(Job.PORTER)).player.cash) // 402.5, rounded half up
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
    fun payRisesSixtyALevelTo890() {
        assertEquals(350, Balance.DEFAULT.shiftPay(laborLevel = 1, role = null))
        assertEquals(590, Balance.DEFAULT.shiftPay(laborLevel = 5, role = null))
        assertEquals(890, Balance.DEFAULT.shiftPay(laborLevel = 10, role = null))
        assertEquals(890, Balance.DEFAULT.shiftPay(laborLevel = 12, role = null)) // no raise above 10
        assertEquals(679, Balance.DEFAULT.shiftPay(laborLevel = 5, role = Role.WORKER)) // 590 x 1.15 = 678.5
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

        val spent = anyone.withPlayer { it.copy(stamina = 25) }.act(Action.WorkShift(Job.PORTER))
        assertEquals(1_500 + 350, spent.player.cash, "the shift is paid before passing out")
        assertTrue(spent.player.mustChooseWake)
    }

    @Test
    fun shiftPayClearsDebtFirst() {
        val owing = anyone.withPlayer { it.copy(cash = 0, debt = 100, unpaidRentDays = 3) }
        val state = owing.act(Action.WorkShift(Job.PORTER))
        assertEquals(0, state.player.debt)
        assertEquals(250, state.player.cash)
    }

    @Test
    fun theActingPlayerWorksTheShift() {
        val two = anyone.copy(players = anyone.players + anyone.player.copy(id = "p2", name = "Second"))
        val state = reduce(two, PlayerAction("p2", Action.WorkShift(Job.PORTER))).state
        assertEquals(Clock.DAY_START, state.players.first { it.id == "p1" }.clock)
        assertEquals(Clock.at(9, 0), state.players.first { it.id == "p2" }.clock)
        assertEquals(1_850, state.players.first { it.id == "p2" }.cash)
    }
}
