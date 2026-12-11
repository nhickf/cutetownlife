package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.data.GameRepository
import com.creativegrpcx.cutetownlife.core.data.NewGame
import com.creativegrpcx.cutetownlife.core.designsystem.ToastType
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Villagers as Roster
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Franchise
import com.creativegrpcx.cutetownlife.core.sim.Outcome
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.RAF
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Skill
import com.creativegrpcx.cutetownlife.core.sim.Vehicle
import com.creativegrpcx.cutetownlife.core.sim.VehicleKind
import com.creativegrpcx.cutetownlife.core.sim.passengersToday
import com.creativegrpcx.cutetownlife.core.sim.ridesFor
import com.creativegrpcx.cutetownlife.core.sim.xp
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
import com.creativegrpcx.cutetownlife.core.ui.FRANCHISE_BOUGHT
import com.creativegrpcx.cutetownlife.core.ui.FRANCHISE_WHAT
import com.creativegrpcx.cutetownlife.core.ui.LEFT_LINE
import com.creativegrpcx.cutetownlife.core.ui.driveTitle
import com.creativegrpcx.cutetownlife.core.ui.passengerFareLine
import com.creativegrpcx.cutetownlife.core.ui.passengerLine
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
 * Driving the tricycle on screen (CTL-1009, D-1503): the franchise card at the chief desk, Join line at the jeep stop
 * and the HUD's line chip, the passenger card when first, take (the drive card) and pass, and the night's transport
 * lines, on the real engine.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class TransportViewModelTest {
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

    /** A farmer (Labor isn't its core skill: a ride's XP is the plain 6) on day 40, 10:00, with cash. */
    @BeforeTest
    fun aFarmer() = runTest {
        fake.newGame(1, NewGame(role = Role.FARMER))
        fake.update { it.copy(date = GameDate(DAY)) }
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

    /** On a tricycle with a franchise, at [clock]. */
    private fun driver(clock: Clock) = human {
        it.copy(
            clock = clock,
            franchise = Franchise(sinceDay = 1),
            vehicles = mapOf(VehicleKind.TRICYCLE to Vehicle(VehicleKind.TRICYCLE, riddenOn = DAY)),
            riding = VehicleKind.TRICYCLE,
        )
    }

    private fun WorldViewModel.toDesk() {
        onAction(WorldAction.Moved(ORE_ROW_DOOR))
        onAction(WorldAction.Moved(BY_THE_DESK))
    }

    /** Joins the line at the stop with the context button. */
    private fun WorldViewModel.joinLine() {
        onAction(WorldAction.Moved(BY_THE_STOP))
        assertEquals(Verb.JoinLine, ui.inReach?.verb)
        onAction(WorldAction.Use)
    }

    /** In line before the first rider (05:30), then Wait until one is offered: its card. */
    private fun WorldViewModel.firstPassenger(): PassengerCardUi {
        driver(Clock.at(5, 30))
        joinLine()
        assertNull(ui.passengerCard, "nobody rides before 06:00")
        assertEquals(Verb.WaitRider, ui.inReach?.verb)
        onAction(WorldAction.Use)
        assertTrue(game.sent.any { it is Action.Wait })
        return assertNotNull(ui.passengerCard)
    }

    // ---- The franchise card ----

    @Test
    fun theFranchiseButtonShowsAtTheDeskUntilHeld() = runTest {
        val world = world()
        assertFalse(world.ui.franchiseButton, "not at the desk")
        world.toDesk()
        assertTrue(world.ui.franchiseButton)
        world.onAction(WorldAction.OpenFranchise)
        val card = assertNotNull(world.ui.franchiseCard)
        assertEquals("Tricycle franchise", card.title)
        assertEquals(listOf("₱1,500 at the Village Hall, then ₱150 a season.", FRANCHISE_WHAT), card.lines)
        assertEquals("Get it · ₱1,500", card.buyButton)
        assertNull(card.blocked)
        assertFalse(world.ui.franchiseButton, "the desk's buttons go while the card is open")
        assertTrue(world.ui.holdsWalking)

        world.onAction(WorldAction.CloseFranchise)
        assertNull(world.ui.franchiseCard)
        assertTrue(world.ui.franchiseButton)
        assertTrue(game.sent.none { it is Action.BuyFranchise }, "Not now sends nothing")
    }

    @Test
    fun getItBuysTheFranchiseAndTheButtonGoes() = runTest {
        val world = world()
        world.toDesk()
        world.onAction(WorldAction.OpenFranchise)
        world.onAction(WorldAction.BuyFranchise)
        assertEquals(Action.BuyFranchise, game.sent.last())
        assertNotNull(player.franchise)
        assertEquals(30_000 - 1_500, player.cash)
        assertNull(world.ui.franchiseCard)
        assertFalse(world.ui.franchiseButton, "hidden once held")
        assertEquals(FRANCHISE_BOUGHT, world.ui.toast?.message)
        world.onAction(WorldAction.OpenFranchise)
        assertNull(world.ui.franchiseCard, "the action needs the button")
    }

    @Test
    fun theCardSaysWhyItCantBeBought() = runTest {
        val world = world()
        world.toDesk()
        world.onAction(WorldAction.OpenFranchise)
        human { it.copy(cash = 100) }
        assertEquals("That costs ₱1,500; you have ₱100.", world.ui.franchiseCard?.blocked)
        human { it.copy(cash = 30_000, clock = Clock.at(18, 0)) }
        assertTrue(world.ui.franchiseCard?.blocked.orEmpty().startsWith("Hall open"), world.ui.franchiseCard?.blocked)
    }

    // ---- Join line and the chip ----

    @Test
    fun theStopIsTravelUntilOnATricycleWithAFranchise() = runTest {
        val world = world()
        world.onAction(WorldAction.Moved(BY_THE_STOP))
        assertEquals(Verb.Travel, world.ui.inReach?.verb)
        human { it.copy(franchise = Franchise(sinceDay = 1)) }
        world.onAction(WorldAction.Moved(Tile(13, 3)))
        world.onAction(WorldAction.Moved(BY_THE_STOP))
        assertEquals(Verb.Travel, world.ui.inReach?.verb, "a franchise on foot: still the trip")
        driver(Clock.at(10, 0))
        assertEquals(Verb.JoinLine, world.ui.inReach?.verb)
        assertNull(world.ui.inReach?.blocked)
    }

    @Test
    fun joiningAloneIsFirstInLine() = runTest {
        val world = world()
        driver(Clock.at(5, 30))
        world.joinLine()
        assertEquals(Action.JoinTerminal("stop"), game.sent.last())
        assertEquals(listOf(player.id), engine.terminal.line)
        assertEquals("You're 1st in line. Rainy days bring more riders.", world.ui.toast?.message)
        assertEquals("Line · 1st", world.ui.hud?.lineChip)
    }

    @Test
    fun joiningBehindAnotherDriverNamesThem() = runTest {
        val world = world()
        val other = engine.players.first { !it.human }
        fake.update { it.copy(terminal = it.terminal.copy(line = listOf(other.id))) }
        driver(Clock.at(5, 30))
        world.joinLine()
        assertEquals("You're 2nd in line, behind ${other.name}. Rainy days bring more riders.", world.ui.toast?.message)
        assertEquals("Line · 2nd", world.ui.hud?.lineChip)
        assertNull(world.ui.passengerCard, "riders go to the first in line")
    }

    @Test
    fun leavingTheLineToastsAndTheChipGoes() = runTest {
        val world = world()
        driver(Clock.at(5, 30))
        world.joinLine()
        game.act(Action.LeaveTerminal)
        assertNull(world.ui.hud?.lineChip)
        assertEquals(LEFT_LINE, world.ui.toast?.message)
    }

    // ---- The passenger, take and pass ----

    @Test
    fun waitBringsTheFirstRidersCard() = runTest {
        val world = world()
        val card = world.firstPassenger()
        val passenger = engine.ridesFor(player.id).first()
        assertEquals(passenger.id, card.passengerId)
        val villager = assertNotNull(Roster.byId(passenger.villager))
        assertEquals(
            listOf(passengerLine(villager.name, passenger.to), passengerFareLine(15, villager.pronoun.subject)),
            card.lines,
        )
        assertEquals("Take ${villager.pronoun.objective}", card.takeButton)
        assertEquals("Pass", card.passButton)
        assertNull(card.drive)
        assertTrue(world.ui.holdsWalking)
        // The Wait went to the first arrival of the day.
        assertEquals(engine.passengersToday().first().arrives, player.clock)
    }

    @Test
    fun takeShowsTheDriveCardAndDriveSendsTakeRide() = runTest {
        val world = world()
        val card = world.firstPassenger()
        val passenger = engine.ridesFor(player.id).first()
        world.onAction(WorldAction.TakePassenger(card.passengerId))
        val drive = assertNotNull(world.ui.passengerCard?.drive)
        assertEquals(driveTitle(passenger.to, 3), drive.title)
        assertTrue(drive.title.startsWith("To the "), drive.title)
        assertEquals("Drive", drive.button)
        assertTrue(game.sent.none { it is Action.TakeRide }, "Take sends nothing yet")

        val cash = player.cash
        val labor = player.xp(Skill.LABOR)
        val clock = player.clock
        world.onAction(WorldAction.DriveRide(card.passengerId))
        assertEquals(Action.TakeRide(card.passengerId), game.sent.last())
        assertEquals(cash + 15, player.cash)
        assertEquals(labor + 6, player.xp(Skill.LABOR))
        assertEquals(clock.minutes + 3, player.clock.minutes)
        assertEquals("+₱15 · +6 Labor XP", world.ui.toast?.message)
        assertEquals(ToastType.Positive, world.ui.toast?.type)
        assertEquals("Line · 1st", world.ui.hud?.lineChip, "back to the end of the line (alone: first)")
        assertTrue(world.ui.passengerCard?.passengerId != card.passengerId)
    }

    @Test
    fun backOnTheDriveCardGoesBackToThePassenger() = runTest {
        val world = world()
        val card = world.firstPassenger()
        world.onAction(WorldAction.TakePassenger(card.passengerId))
        assertNotNull(world.ui.passengerCard?.drive)
        world.onAction(WorldAction.Back)
        assertNull(world.ui.passengerCard?.drive)
        assertEquals(card.passengerId, world.ui.passengerCard?.passengerId)
    }

    @Test
    fun passingAloneGivesTheRiderToRaf() = runTest {
        val world = world()
        val card = world.firstPassenger()
        val name = Roster.byId(engine.ridesFor(player.id).first().villager)?.name
        world.onAction(WorldAction.PassPassenger(card.passengerId))
        assertEquals(Action.PassRide(card.passengerId), game.sent.last())
        assertEquals(RAF, engine.terminal.done[card.passengerId])
        assertEquals("$name rides with Raf.", world.ui.toast?.message)
        assertTrue(world.ui.passengerCard?.passengerId != card.passengerId)
    }

    // ---- The night ----

    @Test
    fun theNightHasTheTransportLines() = runTest {
        val world = world()
        val card = world.firstPassenger()
        world.onAction(WorldAction.TakePassenger(card.passengerId))
        world.onAction(WorldAction.DriveRide(card.passengerId))
        game.act(Action.Sleep)
        val night = assertNotNull(world.ui.night)
        assertEquals(listOf("Tricycle rides · 1", "Fuel"), night.transport.map { it.label })
        assertEquals(15, night.transport[0].amount)
        assertEquals(-30, night.transport[1].amount)
        assertEquals("Transport net", night.transportNet?.label)
        assertEquals(-15, night.transportNet?.amount)
        assertTrue(night.today.none { it.label == "Fuel" || it.label == "Fares" })
        assertEquals(night.total.amount, night.moneyLines.sumOf { it.amount ?: 0L })
    }

    @Test
    fun aDayWithoutRidesKeepsFuelInToday() = runTest {
        val world = world()
        driver(Clock.at(10, 0))
        game.act(Action.Sleep)
        val night = assertNotNull(world.ui.night)
        assertTrue(night.transport.isEmpty())
        assertNull(night.transportNet)
        assertEquals(-30, night.today.single { it.label == "Fuel" }.amount)
    }

    private companion object {
        const val DAY = 40
        val ORE_ROW_DOOR = Tile(11, 0)
        val BY_THE_DESK = Tile(6, 2)
        val BY_THE_STOP = Tile(13, 4)
    }
}
