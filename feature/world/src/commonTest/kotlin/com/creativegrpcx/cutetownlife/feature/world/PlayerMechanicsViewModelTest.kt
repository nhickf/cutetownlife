package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.data.Connection
import com.creativegrpcx.cutetownlife.core.data.GameRepository
import com.creativegrpcx.cutetownlife.core.data.PlayerToday
import com.creativegrpcx.cutetownlife.core.data.ServerInfo
import com.creativegrpcx.cutetownlife.core.data.ServerPlayer
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Balance
import com.creativegrpcx.cutetownlife.core.sim.Notice
import com.creativegrpcx.cutetownlife.core.sim.NoticeFrom
import com.creativegrpcx.cutetownlife.core.sim.NoticeKind
import com.creativegrpcx.cutetownlife.core.sim.Outcome
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.PlayerAction
import com.creativegrpcx.cutetownlife.core.sim.Rejection
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Skill
import com.creativegrpcx.cutetownlife.core.sim.TradesCourse
import com.creativegrpcx.cutetownlife.core.sim.Vehicle
import com.creativegrpcx.cutetownlife.core.sim.VehicleKind
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.reduce
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
import com.creativegrpcx.cutetownlife.core.ui.MECHANIC_ASKED_TOAST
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
 * Player mechanics on screen (CTL-1021): the breakdown card's Ask a player button, the board's "Fix Mara's tricycle"
 * card, the Repair button at the jeep stop and the VEHICLE_FIXED words, on the real engine. You are the mechanic; Mara
 * (p9) owns the broken tricycle.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class PlayerMechanicsViewModelTest {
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

    @BeforeTest
    fun openTheSlot() = runTest {
        fake.open(1)
        // Mara: a copy of you with a broken tricycle, before you get the Trades certificate.
        fake.update { s ->
            val you = s.players.first { it.human }
            val mara = you.copy(
                id = "p9",
                name = "Mara",
                role = Role.VENDOR,
                deviceId = "d-p9",
                clock = Clock.at(9, 0),
                stamina = 100,
                cash = 5_000,
                vehicles = mapOf(VehicleKind.TRICYCLE to Vehicle(VehicleKind.TRICYCLE, condition = 30, broken = true)),
            )
            s.copy(players = s.players + mara)
        }
    }

    private fun TestScope.world(): WorldViewModel {
        val viewModel = WorldViewModel(slot = 1, game = game, resources = TestMaps)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
        return viewModel
    }

    private val WorldViewModel.ui get() = state.value
    private val player get() = fake.game.value!!.player
    private val engine get() = fake.game.value!!.state
    private val mara get() = engine.players.first { it.id == "p9" }

    private fun human(change: (Player) -> Player) = fake.update { s ->
        s.copy(players = s.players.map { if (it.id == s.players.first { p -> p.human }.id) change(it) else it })
    }

    private fun certify(id: String, level: Int = 2) = fake.update { s ->
        s.copy(
            players = s.players.map {
                if (it.id != id) {
                    it
                } else {
                    it.copy(
                        trades = TradesCourse(enrolledOn = 1, classesDone = 3, lastClassOn = 1, certifiedOn = 1),
                        skillMilliXp = it.skillMilliXp + (Skill.TRADES to Balance.XP_FOR_LEVEL[level - 1] * 1_000),
                        inventory = it.inventory.add(ItemIds.SPARE_PARTS, 2, s.date),
                        stamina = 100,
                        clock = Clock.at(9, 0),
                    )
                }
            },
        )
    }

    private fun server(): (ServerInfo?) -> ServerInfo = {
        ServerInfo(
            worldId = "w",
            worldName = "Sampaguita",
            hostName = "Nhick",
            youAreHost = false,
            players = listOf(
                ServerPlayer("p1", player.name, player.role, emptyList(), null, false, PlayerToday.Up(player.clock)),
            ),
            dayWaitsFor = emptyList(),
            timerEndsAt = null,
            connection = Connection.Connected,
            spots = emptyMap(),
        )
    }

    private fun maraAsks() = fake.update {
        reduce(it, PlayerAction("p9", Action.AskForMechanic(VehicleKind.TRICYCLE))).state
    }

    // ---- The breakdown card ----

    @Test
    fun theCardOffersAskAPlayerOnlyOnAServerWithACertifiedHuman() = runTest {
        val tricycle = listOf(VehicleKind.TRICYCLE)
        assertNull(engine.breakdownCard(mara, tricycle, onServer = true)?.askPlayer, "nobody certified")
        certify(player.id)
        assertNull(engine.breakdownCard(mara, tricycle, onServer = false)?.askPlayer, "offline")
        val card = assertNotNull(engine.breakdownCard(mara, tricycle, onServer = true))
        assertEquals("Ask a player · ₱250", card.askPlayer)
        assertFalse(card.asked)
        assertNull(card.askBlocked)
        assertNull(engine.breakdownCard(player, tricycle, onServer = true), "yours isn't broken")
    }

    @Test
    fun onceAskedTheButtonReadsAskedAndIsDisabled() = runTest {
        certify(player.id)
        maraAsks()
        val card = assertNotNull(engine.breakdownCard(mara, listOf(VehicleKind.TRICYCLE), onServer = true))
        assertEquals("Asked · a player will come", card.askPlayer)
        assertTrue(card.asked)
    }

    @Test
    fun askingSendsTheActionAndToastsThenTheBoardHasIt() = runTest {
        // You own a broken one this time, and Mara is the certified mechanic.
        human { it.copy(vehicles = mapOf(VehicleKind.TRICYCLE to Vehicle(VehicleKind.TRICYCLE, 30, broken = true))) }
        certify("p9")
        val world = world()
        fake.updateServer(server())
        world.onAction(WorldAction.AskForMechanic(VehicleKind.TRICYCLE))
        assertEquals(listOf<Action>(Action.AskForMechanic(VehicleKind.TRICYCLE)), game.sent)
        assertEquals(MECHANIC_ASKED_TOAST, world.ui.toast?.message)
        assertEquals(player.id, engine.requests.single().fromPlayer)

        world.onAction(WorldAction.AskForMechanic(VehicleKind.TRICYCLE))
        assertEquals("Already asked", world.ui.toast?.message)
    }

    @Test
    fun theRefusalsHaveWords() {
        assertEquals("Already asked", Rejection.MechanicAsked(VehicleKind.TRICYCLE).message())
        assertEquals("No player mechanic", Rejection.NoMechanic.message())
        assertEquals("Your own request", Rejection.OwnRequest(3).message())
    }

    // ---- The board's card ----

    @Test
    fun aPlayersVehicleCardNamesTheOwnerAndTheStop() = runTest {
        certify(player.id)
        maraAsks()
        human { it.copy(trades = null) }
        val card = engine.requestsView(player).open.single()
        assertEquals("Fix Mara's tricycle", card.title)
        assertEquals("Mara", card.name)
        assertEquals("At the jeep stop · 1 h · 10 stamina · 1 spare part · Trades 2", card.have)
        assertEquals("₱250", card.pay)
        assertTrue(card.repair)
        assertTrue(card.canTake)
        assertEquals("Needs the Trades course", card.note)
        certify(player.id)
        assertNull(engine.requestsView(player).open.single().note)
    }

    @Test
    fun theOwnersOwnCardCantBeTaken() = runTest {
        certify(player.id)
        maraAsks()
        val card = engine.requestsView(mara).open.single()
        assertFalse(card.canTake)
        assertEquals("Your own request", card.takeBlocked)
        assertNull(card.note)
    }

    // ---- The jeep stop ----

    @Test
    fun theStopOffersRepairToTheTakerAndFinishRequestFixesTheOwnersVehicle() = runTest {
        certify(player.id)
        maraAsks()
        val id = engine.requests.single().id
        fake.act(Action.TakeRequest(id))
        assertEquals(listOf("stop"), engine.repairPlaces(player))
        val world = world()
        world.onAction(WorldAction.Moved(BY_THE_STOP))
        val reach = assertNotNull(world.ui.inReach)
        assertEquals(Verb.Repair, reach.verb)
        assertNull(reach.blocked)
        val cash = mara.cash

        world.onAction(WorldAction.Use)

        assertEquals(
            listOf<Action>(Action.FinishRequest(id, "stop")),
            game.sent.filterIsInstance<Action.FinishRequest>(),
        )
        assertFalse(mara.vehicles.getValue(VehicleKind.TRICYCLE).broken)
        assertEquals(cash - 250, mara.cash)
        assertEquals("Fixed Mara's tricycle: +₱250.", world.ui.toast?.message)
        val notice = mara.inbox.single { it.kind == NoticeKind.VEHICLE_FIXED }
        assertEquals(
            "${player.name} fixed your tricycle at the jeep stop for ₱250.",
            mara.noticeText(notice) { id2 -> engine.players.firstOrNull { it.id == id2 }?.name },
        )
    }

    @Test
    fun anUntakenAskLeavesTheStopAlone() = runTest {
        certify(player.id)
        maraAsks()
        val world = world()
        world.onAction(WorldAction.Moved(BY_THE_STOP))
        assertTrue(world.ui.inReach?.verb != Verb.Repair)
    }

    // ---- Words ----

    @Test
    fun theNoticeWithoutAPlayerNameStillReads() {
        val notice = Notice(1, NoticeFrom.VILLAGE_HALL, NoticeKind.VEHICLE_FIXED, listOf("TRICYCLE", "p1", "250"))
        assertEquals("A player fixed your tricycle at the jeep stop for ₱250.", mara.noticeText(notice))
    }

    private companion object {
        val BY_THE_STOP = Tile(13, 4)
    }
}
