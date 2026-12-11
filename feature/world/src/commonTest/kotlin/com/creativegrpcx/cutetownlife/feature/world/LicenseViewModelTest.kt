package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.data.GameRepository
import com.creativegrpcx.cutetownlife.core.data.NewGame
import com.creativegrpcx.cutetownlife.core.designsystem.ToastType
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.LicenseQuiz
import com.creativegrpcx.cutetownlife.core.sim.Notice
import com.creativegrpcx.cutetownlife.core.sim.NoticeFrom
import com.creativegrpcx.cutetownlife.core.sim.NoticeKind
import com.creativegrpcx.cutetownlife.core.sim.Outcome
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Storm
import com.creativegrpcx.cutetownlife.core.sim.StormStrength
import com.creativegrpcx.cutetownlife.core.sim.Vehicle
import com.creativegrpcx.cutetownlife.core.sim.VehicleKind
import com.creativegrpcx.cutetownlife.core.sim.licenseQuestions
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

/**
 * The license test, breakdowns and storm warnings on screen (CTL-1007, D-1502): the License test button at the chief
 * desk, the five question screens and the result card, the breakdown morning and its card, the typhoon eve's words and
 * toast, and the landfall card's vehicle lines, on the real engine.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class LicenseViewModelTest {
    @BeforeTest
    fun mainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun reset() = Dispatchers.resetMain()

    private class Recording(private val fake: FakeGameRepository) : GameRepository by fake {
        val sent = mutableListOf<Action>()

        override suspend fun act(action: Action): Outcome? {
            if (action !is Action.ClaimDailyGoal) sent += action
            return fake.act(action)
        }
    }

    private val fake = FakeGameRepository()
    private val game = Recording(fake)

    /** A worker on day 40, 10:00 (the Hall is open), with cash for the fee. */
    @BeforeTest
    fun aWorker() = runTest {
        fake.newGame(1, NewGame(role = Role.WORKER))
        fake.update { it.copy(date = GameDate(40)) }
        human { it.copy(clock = Clock.at(10, 0), stamina = 500, cash = 30_000) }
    }

    private fun TestScope.world(): WorldViewModel {
        val viewModel = WorldViewModel(slot = 1, game = game, resources = TestMaps)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
        return viewModel
    }

    private val WorldViewModel.ui get() = state.value
    private val player get() = fake.game.value!!.player
    private val engine get() = fake.game.value!!.state

    private fun human(change: (Player) -> Player) = fake.update { s ->
        s.copy(players = s.players.map { if (it.human) change(it) else it })
    }

    private fun WorldViewModel.toDesk() {
        onAction(WorldAction.Moved(ORE_ROW_DOOR))
        onAction(WorldAction.Moved(BY_THE_DESK))
    }

    private fun WorldViewModel.openTest(): LicenseTestUi {
        toDesk()
        assertTrue(ui.licenseButton)
        onAction(WorldAction.OpenLicenseTest)
        return assertNotNull(ui.licenseTest)
    }

    /** Today's right answers, from the engine's own quiz. */
    private fun rightAnswers() = engine.licenseQuestions(player.id).map { q ->
        LicenseQuiz.QUESTIONS.single { it.id == q.id }.correct
    }

    private fun WorldViewModel.takeTheTest(answers: List<Int>) {
        openTest()
        onAction(WorldAction.StartLicenseTest)
        assertEquals(LicenseStage.Questions, ui.licenseTest?.stage)
        onAction(WorldAction.SubmitLicenseTest(answers))
    }

    // ---- The button and the intro ----

    @Test
    fun theButtonShowsAtTheDeskUnlicensedAndGoesOnceLicensed() = runTest {
        val world = world()
        assertFalse(world.ui.licenseButton, "not at the desk")
        world.toDesk()
        assertTrue(world.ui.licenseButton)
        world.onAction(WorldAction.OpenLicenseTest)
        assertNotNull(world.ui.licenseTest)
        assertFalse(world.ui.licenseButton, "the buttons go while the card is open")
        assertTrue(world.ui.holdsWalking)

        world.onAction(WorldAction.CloseLicenseTest)
        assertNull(world.ui.licenseTest)
        assertTrue(world.ui.licenseButton)
        assertFalse(world.ui.holdsWalking)

        human { it.copy(license = com.creativegrpcx.cutetownlife.core.sim.License(sinceDay = 3)) }
        assertFalse(world.ui.licenseButton, "hidden once licensed")
        world.onAction(WorldAction.OpenLicenseTest)
        assertNull(world.ui.licenseTest, "the action needs the button")
    }

    @Test
    fun theIntroNamesTheFeeAndThePassScore() = runTest {
        val intro = world().openTest()
        assertEquals(LicenseStage.Intro, intro.stage)
        assertEquals("Driver's license test", intro.title)
        assertEquals("₱300: 5 quick questions about the road. Pass with 4.", intro.intro)
        assertEquals("Take the test · ₱300", intro.takeButton)
        assertNull(intro.blocked)
    }

    @Test
    fun theIntroSaysWhyItCantBeTakenAndTakeDoesNothing() = runTest {
        val world = world()
        human { it.copy(clock = Clock.at(18, 0)) }
        val closed = world.openTest()
        assertTrue(closed.blocked.orEmpty().startsWith("Hall open"), closed.blocked)
        world.onAction(WorldAction.StartLicenseTest)
        assertEquals(LicenseStage.Intro, world.ui.licenseTest?.stage)

        human { it.copy(clock = Clock.at(10, 0), licenseTestedOn = engine.date.day) }
        assertEquals("One try a day: test again tomorrow.", world.ui.licenseTest?.blocked)
        human { it.copy(licenseTestedOn = null, cash = 100) }
        assertEquals("That costs ₱300; you have ₱100.", world.ui.licenseTest?.blocked)
        world.onAction(WorldAction.StartLicenseTest)
        assertEquals(LicenseStage.Intro, world.ui.licenseTest?.stage)
        assertTrue(game.sent.none { it is Action.TakeLicenseTest })
    }

    // ---- The questions and the result ----

    @Test
    fun fiveScreensOfThreeAnswersFromTodaysQuestions() = runTest {
        val world = world()
        world.openTest()
        world.onAction(WorldAction.StartLicenseTest)
        val test = assertNotNull(world.ui.licenseTest)
        assertEquals(LicenseStage.Questions, test.stage)
        assertEquals(5, test.questions.size)
        assertEquals((1..5).map { "Question $it of 5" }, test.questions.map { it.counter })
        test.questions.forEach { assertEquals(3, it.answers.size, it.question) }
        val ids = engine.licenseQuestions(player.id).map { it.id }
        ids.zip(test.questions).forEach { (id, q) ->
            assertEquals(com.creativegrpcx.cutetownlife.core.ui.licenseQuestion(id)?.question, q.question)
        }
        assertTrue(game.sent.none { it is Action.TakeLicenseTest }, "nothing is sent while answering")
        assertEquals(30_000, player.cash, "nothing is paid during the questions")
    }

    @Test
    fun rightAnswersPassAndGiveTheLicense() = runTest {
        val world = world()
        world.takeTheTest(rightAnswers())
        val result = assertNotNull(world.ui.licenseTest)
        assertEquals(LicenseStage.Result, result.stage)
        assertEquals("5 of 5: you passed. Drive safe!", result.result)
        assertNotNull(player.license)
        assertEquals(30_000 - 300, player.cash)
        assertEquals(1, game.sent.count { it is Action.TakeLicenseTest })

        world.onAction(WorldAction.CloseLicenseTest)
        assertNull(world.ui.licenseTest)
        assertFalse(world.ui.licenseButton, "licensed: the button is gone")
    }

    @Test
    fun threeRightFailsAndTheFeeIsPaid() = runTest {
        val world = world()
        val mixed = rightAnswers().mapIndexed { i, a -> if (i < 3) a else (a + 1) % 3 }
        world.takeTheTest(mixed)
        assertEquals("3 of 5: try again tomorrow.", world.ui.licenseTest?.result)
        assertNull(player.license)
        assertEquals(30_000 - 300, player.cash)
        world.onAction(WorldAction.CloseLicenseTest)
        // Tomorrow's try: one a day.
        world.toDesk()
        world.onAction(WorldAction.OpenLicenseTest)
        assertEquals("One try a day: test again tomorrow.", world.ui.licenseTest?.blocked)
    }

    @Test
    fun aRefusedSubmitToastsAndCloses() = runTest {
        val world = world()
        world.takeTheTest(listOf(0, 1))
        assertNull(world.ui.licenseTest)
        val toast = assertNotNull(world.ui.toast)
        assertEquals("Answer all 5 questions first.", toast.message)
        assertEquals(ToastType.Warning, toast.type)
    }

    @Test
    fun backAndCloseSendNothing() = runTest {
        val world = world()
        world.openTest()
        world.onAction(WorldAction.StartLicenseTest)
        world.onAction(WorldAction.Back)
        assertNull(world.ui.licenseTest)
        assertTrue(game.sent.none { it is Action.TakeLicenseTest })
        assertEquals(30_000, player.cash)
    }

    // ---- Breakdowns ----

    private fun breakableMotorcycle() {
        fake.update { s ->
            s.copy(
                tunables = s.tunables.copy(
                    stormTenthsPerSeason = emptyMap(),
                    government = s.tunables.government.copy(
                        town = s.tunables.government.town.copy(
                            vehicles = s.tunables.government.town.vehicles.copy(breakdownPermillePerPoint = 1_000),
                        ),
                    ),
                ),
            )
        }
        human {
            it.copy(
                vehicles = mapOf(
                    VehicleKind.MOTORCYCLE to
                        Vehicle(VehicleKind.MOTORCYCLE, condition = 40, riddenOn = engine.date.day),
                ),
            )
        }
    }

    @Test
    fun theBreakdownMorningHasItsLineFirstAndACardAfterTheCards() = runTest {
        val world = world()
        breakableMotorcycle()
        fake.act(Action.Sleep)
        assertTrue(player.vehicles.getValue(VehicleKind.MOTORCYCLE).broken)
        assertNull(world.ui.breakdown, "not over the night summary")
        world.onAction(WorldAction.DismissNight)
        val morning = assertNotNull(world.ui.morning)
        assertEquals("Your motorcycle broke down. Condition was 37%.", morning.today.first())
        assertNull(world.ui.breakdown, "not over the morning card")
        world.onAction(WorldAction.DismissMorning)
        if (world.ui.stray != null) world.onAction(WorldAction.PostponeStray)
        val card = assertNotNull(world.ui.breakdown)
        assertEquals("Broke down", card.title)
        assertEquals(
            listOf("Your motorcycle broke down. Condition was 37%.", "Walk it home, or call a mechanic to come."),
            card.lines,
        )
        assertEquals("Walk it home", card.walkButton)
        assertEquals("Wait 60 min, then call · ₱370", card.mechanic)
        assertTrue(world.ui.holdsWalking)
    }

    @Test
    fun walkItHomeClosesTheCardAndTheVehicleStaysBroken() = runTest {
        val world = world()
        breakableMotorcycle()
        fake.act(Action.Sleep)
        world.onAction(WorldAction.DismissNight)
        world.onAction(WorldAction.DismissMorning)
        if (world.ui.stray != null) world.onAction(WorldAction.PostponeStray)
        assertNotNull(world.ui.breakdown)
        world.onAction(WorldAction.WalkItHome)
        assertNull(world.ui.breakdown)
        assertTrue(player.vehicles.getValue(VehicleKind.MOTORCYCLE).broken)
        assertFalse(world.ui.holdsWalking)
    }

    @Test
    fun callingTheMechanicRepairsItAndTheCardGoes() = runTest {
        val world = world()
        breakableMotorcycle()
        fake.act(Action.Sleep)
        world.onAction(WorldAction.DismissNight)
        world.onAction(WorldAction.DismissMorning)
        if (world.ui.stray != null) world.onAction(WorldAction.PostponeStray)
        val early = assertNotNull(world.ui.breakdown)
        // The mechanic answers from 06:00: before then the button waits first, judged as at the opening.
        assertTrue(player.clock < Clock.at(6, 0))
        val wait = Clock.at(6, 0).minutes - player.clock.minutes
        assertEquals(wait, early.waitMinutes)
        assertEquals("Wait $wait min, then call · ₱370", early.mechanic)
        assertNull(early.blocked)

        world.onAction(WorldAction.WaitForMechanic(VehicleKind.MOTORCYCLE, early.waitMinutes))
        assertFalse(player.vehicles.getValue(VehicleKind.MOTORCYCLE).broken)
        assertNull(world.ui.breakdown)
        assertEquals("The mechanic fixed your motorcycle for ₱370.", world.ui.toast?.message)
    }

    // ---- The storm's words ----

    private fun stormNotice(day: Int, carport: Boolean = false) =
        Notice(day, NoticeFrom.VILLAGE_HALL, NoticeKind.VEHICLE_STORM, listOf("TYPHOON", carport.toString()))

    @Test
    fun theEvesNoticeNamesTheOneVehicleOwned() = runTest {
        val trike = Vehicle(VehicleKind.TRICYCLE)
        val one = player.copy(vehicles = mapOf(VehicleKind.TRICYCLE to trike))
        assertEquals(
            "Typhoon tomorrow: no carport, so the tricycle may be damaged.",
            one.noticeText(stormNotice(40)),
        )
        assertEquals(
            "Typhoon tomorrow: park the tricycle at home under the carport.",
            one.noticeText(stormNotice(40, carport = true)),
        )
        val two = one.copy(vehicles = one.vehicles + (VehicleKind.BICYCLE to Vehicle(VehicleKind.BICYCLE)))
        assertEquals("Typhoon tomorrow: no carport, so your vehicles may be damaged.", two.noticeText(stormNotice(40)))
        val leased = one.copy(vehicles = mapOf(VehicleKind.TRICYCLE to trike.copy(leased = true)))
        assertEquals(
            "Typhoon tomorrow: no carport, so your vehicles may be damaged.",
            leased.noticeText(stormNotice(40)),
        )
    }

    @Test
    fun theEveningToastComesOnceFrom18() = runTest {
        val world = world()
        human {
            it.copy(
                clock = Clock.at(17, 0),
                vehicles = mapOf(VehicleKind.TRICYCLE to Vehicle(VehicleKind.TRICYCLE)),
                inbox = it.inbox + stormNotice(engine.date.day),
            )
        }
        assertNull(world.ui.toast, "not before 18:00")
        game.act(Action.Wait(60))
        val toast = assertNotNull(world.ui.toast)
        assertEquals("Typhoon tomorrow: no carport, so the tricycle may be damaged.", toast.message)
        assertEquals(ToastType.Warning, toast.type)
        world.onAction(WorldAction.ToastShown)
        game.act(Action.Wait(30))
        assertNull(world.ui.toast, "once a day")
    }

    // ---- The landfall card ----

    @Test
    fun theLandfallCardListsTheVehicleDamage() = runTest {
        val world = world()
        human { it.copy(vehicles = mapOf(VehicleKind.TRICYCLE to Vehicle(VehicleKind.TRICYCLE))) }
        fake.update { s ->
            s.copy(
                storms = listOf(Storm(StormStrength.TYPHOON, GameDate(s.date.day + 1), s.date, 40)),
                tunables = s.tunables.copy(stormTenthsPerSeason = emptyMap()),
            )
        }
        fake.act(Action.Sleep)
        val card = assertNotNull(world.ui.landfall)
        assertEquals(listOf("Tricycle −20% condition"), card.vehicles)
        assertEquals(80, player.vehicles.getValue(VehicleKind.TRICYCLE).condition)
    }

    @Test
    fun noVehiclesNoLines() = runTest {
        val world = world()
        fake.update { s ->
            s.copy(
                storms = listOf(Storm(StormStrength.TYPHOON, GameDate(s.date.day + 1), s.date, 40)),
                tunables = s.tunables.copy(stormTenthsPerSeason = emptyMap()),
            )
        }
        fake.act(Action.Sleep)
        assertEquals(emptyList(), world.ui.landfall?.vehicles)
    }

    private companion object {
        val ORE_ROW_DOOR = Tile(11, 0)
        val BY_THE_DESK = Tile(6, 2)
    }
}

/** The quiz's answers in Compose state (CTL-1007): the question shown, the answers given, done after the last. */
class LicenseQuizRunTest {
    @Test
    fun itStepsThroughTheQuestionsAndKeepsTheAnswers() {
        val run = LicenseQuizRun(total = 3)
        assertEquals(0, run.index)
        assertFalse(run.done)
        run.answer(2)
        assertEquals(1, run.index)
        run.answer(0)
        assertFalse(run.done)
        run.answer(1)
        assertTrue(run.done)
        assertEquals(listOf(2, 0, 1), run.answers)
        // Nothing after the last.
        run.answer(0)
        assertEquals(listOf(2, 0, 1), run.answers)
        assertEquals(3, run.index)
    }
}
