package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

/** CTL-1003: the driver's license test at the Village Hall, five of ten questions a day, pass at 4 of 5. */
class LicenseTest {
    private val GameState.player: Player get() = players.single()

    private fun GameState.withPlayer(change: (Player) -> Player) = copy(players = listOf(change(player)))

    private fun GameState.act(action: Action): Outcome {
        val outcome = reduce(this, action)
        assertNull(outcome.rejection, "$action")
        return outcome
    }

    private fun GameState.refused(action: Action): Rejection? = reduce(this, action).rejection

    /** A farmer at the Village Hall at 09:00 with cash. */
    private val atHall = GameState.newFarmer(seed = 1).withPlayer { it.copy(clock = Clock.at(9, 0), cash = 2_000) }

    private fun GameState.answers(right: Int): List<Int> = licenseQuestions(SOLO_PLAYER_ID).mapIndexed { i, q ->
        if (i <
            right
        ) {
            q.correct
        } else {
            (q.correct + 1) % q.answers
        }
    }

    @Test
    fun theQuizIsTenQuestionsWithThreeAnswersEach() {
        assertEquals(10, LicenseQuiz.QUESTIONS.size)
        assertEquals(10, LicenseQuiz.QUESTIONS.map { it.id }.toSet().size)
        assertTrue(LicenseQuiz.QUESTIONS.all { it.answers == 3 && it.correct in 0 until 3 })
    }

    @Test
    fun fiveQuestionsStableWithinADayAndDifferentAcrossDaysAndPlayers() {
        val today = licenseQuestions(worldSeed = 7, day = 3, playerId = "p1", count = 5)
        assertEquals(5, today.size)
        assertEquals(5, today.toSet().size)
        assertEquals(today, licenseQuestions(worldSeed = 7, day = 3, playerId = "p1", count = 5))
        // The same player's picks differ across days, and players' differ on a day.
        val days = (1..10).map { licenseQuestions(7, it, "p1", 5) }.toSet()
        assertTrue(days.size > 1)
        val players = (1..10).map { licenseQuestions(7, 3, "p$it", 5) }.toSet()
        assertTrue(players.size > 1)
        // Through the state: the same all day, whatever the clock.
        val later = atHall.withPlayer { it.copy(clock = Clock.at(16, 0)) }
        assertEquals(atHall.licenseQuestions(SOLO_PLAYER_ID), later.licenseQuestions(SOLO_PLAYER_ID))
    }

    @Test
    fun fourOrFiveRightPassAndGiveTheLicense() {
        listOf(4, 5).forEach { right ->
            val outcome = atHall.act(Action.TakeLicenseTest(atHall.answers(right)))
            assertEquals(LicenseTestResult(score = right, passed = true), outcome.licenseTest)
            assertEquals(License(sinceDay = atHall.date.day), outcome.state.player.license)
        }
    }

    @Test
    fun threeRightFailsAndKeepsTheFee() {
        val outcome = atHall.act(Action.TakeLicenseTest(atHall.answers(3)))
        assertEquals(LicenseTestResult(score = 3, passed = false), outcome.licenseTest)
        assertNull(outcome.state.player.license)
        assertEquals(2_000 - 300L, outcome.state.player.cash)
        assertEquals(atHall.date.day, outcome.state.player.licenseTestedOn)
    }

    @Test
    fun theFeeIsAPermitIntoTheFundAndTheTestTakesFifteenMinutesNoStamina() {
        val outcome = atHall.act(Action.TakeLicenseTest(atHall.answers(5)))
        val p = outcome.state.player
        assertEquals(2_000 - 300L, p.cash)
        assertEquals(-300L, p.flowsToday[MoneyFlow.PERMITS])
        assertEquals(Clock.at(9, 15), p.clock)
        assertEquals(atHall.player.stamina, p.stamina)
        assertTrue(MoneyFlow.PERMITS in FUND_INCOME)
        assertEquals(FundLine.PERMITS, FUND_INCOME_LINES[MoneyFlow.PERMITS])
        // At night the fund's permits line takes the fee in.
        val tested = outcome.state.act(Action.Sleep).state
        val untested = atHall.withPlayer { it.copy(clock = Clock.at(9, 15)) }.act(Action.Sleep).state
        val line = { s: GameState -> s.fundBook.thisSeason.lines[FundLine.PERMITS] ?: 0L }
        assertEquals(300L, line(tested) - line(untested))
    }

    @Test
    fun theFeeIsInflated() {
        val inflated = atHall.copy(priceIndexPermille = 1_100)
        assertEquals(330L, inflated.licensePrice())
        val outcome = inflated.act(Action.TakeLicenseTest(inflated.answers(5)))
        assertEquals(2_000 - 330L, outcome.state.player.cash)
    }

    @Test
    fun oneTryADayAndAgainTomorrow() {
        val failed = atHall.act(Action.TakeLicenseTest(atHall.answers(0))).state
        assertEquals(Rejection.TestedToday, failed.refused(Action.TakeLicenseTest(failed.answers(5))))
        assertEquals(Rejection.TestedToday, failed.licenseRefusal(SOLO_PLAYER_ID))
        val tomorrow = failed.act(Action.Sleep).state.withPlayer { it.copy(clock = Clock.at(9, 0), cash = 2_000) }
        assertNotEquals(failed.date, tomorrow.date)
        assertNull(tomorrow.licenseRefusal(SOLO_PLAYER_ID))
        val passed = tomorrow.act(Action.TakeLicenseTest(tomorrow.answers(4))).state
        assertEquals(License(sinceDay = tomorrow.date.day), passed.player.license)
        assertEquals(Rejection.AlreadyLicensed, passed.licenseRefusal(SOLO_PLAYER_ID))
    }

    @Test
    fun theHallsHoursAndTheOtherRefusals() {
        val test = Action.TakeLicenseTest(atHall.answers(5))
        val hall = atHall.tunables.government
        val closed = Rejection.HallClosed(hall.hallOpens, hall.hallCloses)
        assertEquals(closed, atHall.withPlayer { it.copy(clock = Clock.at(7, 59)) }.refused(test))
        assertEquals(closed, atHall.withPlayer { it.copy(clock = Clock.at(17, 0)) }.refused(test))
        assertNull(atHall.withPlayer { it.copy(clock = Clock.at(8, 0)) }.refused(test))
        assertNull(atHall.withPlayer { it.copy(clock = Clock.at(16, 59)) }.refused(test))
        assertEquals(
            Rejection.NotHere(VILLAGE_HALL_PLACE),
            atHall.withPlayer { it.copy(mining = it.mining.copy(atQuarry = true)) }.refused(test),
        )
        assertEquals(
            Rejection.AlreadyLicensed,
            atHall.withPlayer { it.copy(license = License(sinceDay = 1)) }.refused(test),
        )
        assertEquals(
            Rejection.NotEnoughCash(needed = 300, available = 299),
            atHall.withPlayer { it.copy(cash = 299) }.refused(test),
        )
        assertEquals(Rejection.InvalidAnswers(5), atHall.refused(Action.TakeLicenseTest(listOf(0, 1, 2, 0))))
        assertEquals(Rejection.InvalidAnswers(5), atHall.refused(Action.TakeLicenseTest(listOf(0, 1, 2, 0, 3))))
        assertEquals(Rejection.InvalidAnswers(5), atHall.refused(Action.TakeLicenseTest(listOf(0, 1, 2, 0, -1))))
        // A refused test charges nothing and marks no try.
        val refused = reduce(atHall, Action.TakeLicenseTest(emptyList())).state
        assertEquals(atHall, refused)
    }

    @Test
    fun aLicenseSurvivesASaveAndAVersion71SaveHasNobodyLicensed() {
        assertEquals(76, SaveCodec.CURRENT_VERSION)
        val played = atHall.act(Action.TakeLicenseTest(atHall.answers(5))).state
        assertEquals(DecodeResult.Ok(played, SaveCodec.CURRENT_VERSION), SaveCodec.decode(SaveCodec.encode(played)))
        // A version 71 save: no license fields on the players, no license numbers in the vehicle tunables.
        val root = Json.parseToJsonElement(SaveCodec.encode(atHall)).jsonObject
        val state = root.getValue("state").jsonObject
        val players =
            JsonArray(
                state.getValue("players").jsonArray.map {
                    JsonObject(it.jsonObject - "license" - "licenseTestedOn")
                },
            )
        val tunables = state.getValue("tunables").jsonObject
        val government = tunables.getValue("government").jsonObject
        val town = government.getValue("town").jsonObject
        val vehicles = town.getValue("vehicles").jsonObject.let {
            JsonObject(it - "licensePesos" - "licenseQuestions" - "licensePassScore" - "licenseMinutes")
        }
        val oldTunables = JsonObject(
            tunables +
                ("government" to JsonObject(government + ("town" to JsonObject(town + ("vehicles" to vehicles))))),
        )
        val old = JsonObject(
            mapOf(
                "version" to JsonPrimitive(71),
                "state" to JsonObject(state + ("players" to players) + ("tunables" to oldTunables)),
            ),
        )
        val decoded = SaveCodec.decode(old.toString())
        assertEquals(DecodeResult.Ok(atHall, 71), decoded)
    }
}
