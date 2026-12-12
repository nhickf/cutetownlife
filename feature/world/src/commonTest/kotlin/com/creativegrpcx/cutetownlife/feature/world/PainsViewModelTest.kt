package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.data.GameRepository
import com.creativegrpcx.cutetownlife.core.data.NewGame
import com.creativegrpcx.cutetownlife.core.designsystem.ToastType
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Change
import com.creativegrpcx.cutetownlife.core.sim.CleanUpJoin
import com.creativegrpcx.cutetownlife.core.sim.Franchise
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.GrowingPain
import com.creativegrpcx.cutetownlife.core.sim.Holder
import com.creativegrpcx.cutetownlife.core.sim.NightSummary
import com.creativegrpcx.cutetownlife.core.sim.Notice
import com.creativegrpcx.cutetownlife.core.sim.NoticeFrom
import com.creativegrpcx.cutetownlife.core.sim.NoticeKind
import com.creativegrpcx.cutetownlife.core.sim.Office
import com.creativegrpcx.cutetownlife.core.sim.Outcome
import com.creativegrpcx.cutetownlife.core.sim.PainsNight
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Proposal
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Seat
import com.creativegrpcx.cutetownlife.core.sim.TownLevel
import com.creativegrpcx.cutetownlife.core.sim.Weather
import com.creativegrpcx.cutetownlife.core.sim.polluted
import com.creativegrpcx.cutetownlife.core.sim.traffic
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
import com.creativegrpcx.cutetownlife.core.ui.CLEAN_UP_VERB
import com.creativegrpcx.cutetownlife.core.ui.PAINS_ONLY_AT_CITY
import com.creativegrpcx.cutetownlife.core.ui.growingPainLine
import com.creativegrpcx.cutetownlife.core.ui.painEndedNewsLine
import com.creativegrpcx.cutetownlife.core.ui.painNewsLine
import com.creativegrpcx.cutetownlife.core.ui.text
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
 * Growing pains on screen (CTL-1027, D-1504): the Daily's and Today's lines, the Chief's desk rows and pages, the
 * council card's reason, the river's clean-up spot, the "City prices" tag and the night's village lines.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class PainsViewModelTest {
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

    /** A worker on day 40 (Rainy 12), 10:00, rested; the town is a City with growing pains on (the default). */
    @BeforeTest
    fun aCity() = runTest {
        fake.newGame(1, NewGame(role = Role.WORKER))
        fake.update { it.copy(date = GameDate(40), villageFund = 20_000, townLevel = TownLevel.CITY) }
        human { it.copy(clock = Clock.at(10, 0), stamina = 500) }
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

    private fun chief() {
        val id = player.id
        fake.update { it.copy(offices = it.offices.copy(chief = Holder.Player(id))) }
        human { it.copy(office = Office(Seat.CHIEF, 112)) }
    }

    /** 2,000 kg mined: the river is polluted. */
    private fun polluted() = fake.update { it.copy(minedKg = listOf(2_000L)) }

    /** Four franchises held in the world: traffic. */
    private fun traffic() = fake.update { s ->
        s.copy(players = s.players.map { it.copy(franchise = Franchise(1), routeFranchise = Franchise(1)) })
    }

    private fun WorldViewModel.openDesk(): ChiefDeskUi {
        onAction(WorldAction.Moved(ORE_ROW_DOOR))
        onAction(WorldAction.Moved(BY_THE_DESK))
        onAction(WorldAction.OpenChiefDesk)
        return assertNotNull(ui.chiefDesk)
    }

    // ---- The Village Daily, Today and Messages ----

    @Test
    fun theDailyHasALinePerPainRunning() {
        polluted()
        traffic()
        assertTrue(engine.traffic() && engine.polluted())
        val news = engine.villageDaily().news
        assertTrue(painNewsLine(GrowingPain.COSTS) in news)
        assertTrue(painNewsLine(GrowingPain.TRAFFIC) in news)
        assertTrue(painNewsLine(GrowingPain.POLLUTION) in news)
        assertNull(engine.villageDaily().newsEmpty)
    }

    @Test
    fun aVillageHasNoPainNews() {
        fake.update { it.copy(townLevel = TownLevel.VILLAGE) }
        assertTrue(engine.villageDaily().news.none { it in GrowingPain.entries.map(::painNewsLine) })
    }

    @Test
    fun theDailyNamesAPainThatEndedLastNight() {
        fake.update {
            it.copy(
                lastNight = NightSummary(
                    night = it.date,
                    players = emptyList(),
                    weatherTomorrow = Weather.CLEAR,
                    pains = PainsNight(ended = listOf(GrowingPain.POLLUTION)),
                ),
            )
        }
        val news = engine.villageDaily().news
        assertTrue(painEndedNewsLine(GrowingPain.POLLUTION) in news)
        assertFalse(painNewsLine(GrowingPain.POLLUTION) in news, "it isn't running now")
    }

    @Test
    fun theAwayCardReadsTheSameNews() {
        polluted()
        assertTrue(painNewsLine(GrowingPain.POLLUTION) in engine.painNews())
    }

    @Test
    fun todayCountsTheCleanUpWhileTheRiverIsPolluted() {
        assertTrue(engine.villageToday(player).none { it.startsWith("Clean-up drive") })
        polluted()
        fake.update { it.copy(cleanUpJoins = listOf(CleanUpJoin("a", 30), CleanUpJoin("b", 31))) }
        assertEquals("Clean-up drive at the river: 2 of 5 joined", engine.villageToday(player).first())
    }

    @Test
    fun theGrowingPainNoticeShowsInMessages() = runTest {
        val notice = Notice(40, NoticeFrom.VILLAGE_HALL, NoticeKind.GROWING_PAIN, listOf("pollution", "started"))
        human { it.copy(inbox = listOf(notice)) }
        val world = world()
        world.onAction(WorldAction.OpenPhone)
        world.onAction(WorldAction.OpenPhoneApp(PhoneApp.Messages))
        val messages = (world.ui.phone as PhoneSheet.MessagesApp).messages
        assertEquals(growingPainLine(GrowingPain.POLLUTION, started = true), messages.threads.single().lastLine)
        assertEquals(notice.text(), messages.threads.single().lastLine)
    }

    // ---- The Chief's desk ----

    @Test
    fun theDeskHasTheTwoRowsAtCityAndNotBelow() = runTest {
        chief()
        val world = world()
        val rows = world.openDesk().rows
        val tail = rows.map { it.title to it.value }.takeLast(2)
        assertEquals(listOf("Franchise cap" to "Off", "Quarry quota" to "Off"), tail)
        assertEquals(listOf(DeskPage.Franchise, DeskPage.Quota), rows.takeLast(2).map { it.page })

        fake.update { it.copy(franchiseCap = true) }
        assertEquals("On", world.ui.chiefDesk?.rows?.first { it.page == DeskPage.Franchise }?.value)

        fake.update { it.copy(townLevel = TownLevel.TOWN) }
        assertTrue(world.ui.chiefDesk!!.rows.none { it.page == DeskPage.Franchise || it.page == DeskPage.Quota })
    }

    @Test
    fun theFranchisePageSaysWhatItDoesAndSendsTheCap() = runTest {
        chief()
        traffic()
        val world = world()
        world.openDesk()
        world.onAction(WorldAction.OpenDeskFranchise)
        val page = assertNotNull(world.ui.chiefDesk?.franchise)
        assertEquals("Off → On", page.change)
        assertEquals("No new franchises once 3 tricycles and jeepneys hold one.", page.does)
        assertEquals("Eases traffic: motor trips take 25% longer in it.", page.fixes)
        assertEquals("Traffic now: yes", page.now)
        assertTrue(page.send.enabled)

        world.onAction(WorldAction.SendToCouncil)
        assertEquals(listOf<Action>(Action.ProposeChange(Change.CapFranchises(true))), game.sent)
        assertEquals(Change.CapFranchises(true), engine.proposal?.change)
        assertEquals(SENT_TOAST, world.ui.toast?.message)
        assertEquals(DeskPage.Home, world.ui.chiefDesk?.page)
    }

    @Test
    fun theQuotaPageSaysWhatItDoesAndSendsTheQuota() = runTest {
        chief()
        polluted()
        val world = world()
        world.openDesk()
        world.onAction(WorldAction.OpenDeskQuota)
        val page = assertNotNull(world.ui.chiefDesk?.quota)
        assertEquals("Off → On", page.change)
        assertEquals("Each player mines at most 60 kg a day at the quarry.", page.does)
        assertEquals("River polluted now: yes", page.now)

        world.onAction(WorldAction.SendToCouncil)
        assertEquals(listOf<Action>(Action.ProposeChange(Change.QuarryQuota(true))), game.sent)
    }

    @Test
    fun aSwitchedOnCapOffersToTurnItOff() = runTest {
        chief()
        fake.update { it.copy(franchiseCap = true) }
        val world = world()
        world.openDesk()
        world.onAction(WorldAction.OpenDeskFranchise)
        assertEquals("On → Off", world.ui.chiefDesk?.franchise?.change)
        world.onAction(WorldAction.SendToCouncil)
        assertEquals(Action.ProposeChange(Change.CapFranchises(false)), game.sent.single())
    }

    @Test
    fun withGrowingPainsOffTheSendIsDisabledWithWhy() = runTest {
        chief()
        fake.update {
            val g = it.tunables.government
            val pains = g.town.pains.copy(enabled = false)
            it.copy(tunables = it.tunables.copy(government = g.copy(town = g.town.copy(pains = pains))))
        }
        val world = world()
        world.openDesk()
        world.onAction(WorldAction.OpenDeskQuota)
        val send = assertNotNull(world.ui.chiefDesk?.quota?.send)
        assertFalse(send.enabled)
        assertEquals(PAINS_ONLY_AT_CITY, send.why)
        world.onAction(WorldAction.SendToCouncil)
        assertTrue(game.sent.isEmpty())
        assertEquals(ToastType.Warning, world.ui.toast?.type)
    }

    @Test
    fun theCouncilCardGivesTheReasonForBothChanges() {
        val id = player.id
        fun card(change: Change): List<String> {
            fake.update {
                it.copy(
                    offices = it.offices.copy(
                        chief = Holder.Villager("rosa"),
                        council = listOf(Holder.Player(id), Holder.Villager("iris"), Holder.Villager("dante")),
                    ),
                    proposal = Proposal(1, change, by = "rosa", day = 40),
                )
            }
            return engine.councilVoteCard(player)!!.lines
        }
        assertTrue(
            card(Change.CapFranchises(true))[1].endsWith("It would ease traffic."),
            card(Change.CapFranchises(true))[1],
        )
        assertTrue(card(Change.QuarryQuota(true))[1].endsWith("It would ease pollution."))
        assertFalse(card(Change.FiestaBudget(500))[1].contains("It would"))
        assertTrue(engine.proposalRows().any { it.endsWith("It would ease pollution.") }.not())
        card(Change.QuarryQuota(true))
        assertTrue(engine.proposalRows().any { it.endsWith("It would ease pollution.") })
    }

    // ---- The river ----

    private fun WorldViewModel.riverTile(): Tile = Tile(0, 5)

    private fun cleanDay() = human { it.copy(clock = Clock.at(9, 0), stamina = 100) }

    @Test
    fun theCleanUpSpotShowsOnlyWhileThePlaceIsPolluted() = runTest {
        cleanDay()
        val world = world()
        world.onAction(WorldAction.Moved(world.riverTile()))
        assertEquals(Verb.Fish, world.ui.inReach?.verb, "clean river: the fishing spot")

        polluted()
        world.onAction(WorldAction.Moved(Tile(1, 2)))
        world.onAction(WorldAction.Moved(world.riverTile()))
        val reach = assertNotNull(world.ui.inReach)
        assertEquals(Verb.CleanUp, reach.verb, "the clean-up wins over the river's fishing spot")
        assertEquals(CLEAN_UP_VERB, reach.verb.label)
        assertNull(reach.blocked)
        assertEquals("60 min · 10 stamina", reach.cost)
    }

    @Test
    fun theVerbSaysWhyItIsDisabled() {
        polluted()
        human { it.copy(clock = Clock.at(9, 0), stamina = 100) }
        assertNull(engine.cleanUpVerb(player).blocked)
        human { it.copy(stamina = 4) }
        assertEquals("Too tired", engine.cleanUpVerb(player).blocked?.label)
        human { it.copy(stamina = 100, clock = Clock.at(16, 30)) }
        assertEquals("Too late", engine.cleanUpVerb(player).blocked?.label)
        human { it.copy(clock = Clock.at(5, 30)) }
        assertEquals("From 6:00", engine.cleanUpVerb(player).blocked?.label)
        fake.update { it.copy(cleanUpJoins = listOf(CleanUpJoin(player.id, 40))) }
        human { it.copy(clock = Clock.at(9, 0)) }
        assertEquals("Done today", engine.cleanUpVerb(player).blocked?.label)
    }

    @Test
    fun cleanUpSendsJoinCleanUpAndToastsTheCount() = runTest {
        polluted()
        cleanDay()
        fake.update { it.copy(cleanUpJoins = listOf(CleanUpJoin("a", 30), CleanUpJoin("b", 31))) }
        val world = world()
        world.onAction(WorldAction.Moved(world.riverTile()))
        world.onAction(WorldAction.Use)

        assertEquals(listOf<Action>(Action.JoinCleanUp("River")), game.sent)
        assertEquals("Thank you! The river is a little cleaner. 3 of 5 joined.", world.ui.toast?.message)
        assertEquals(ToastType.Positive, world.ui.toast?.type)
        assertEquals("FX/Sparkle", world.ui.feedback?.fx?.sprite)
        assertEquals(Tile(0, 5), world.ui.feedback?.fx?.tile)
        assertEquals(3, engine.cleanUpJoins.size)
    }

    @Test
    fun theFifthTurnCleansTheRiver() = runTest {
        polluted()
        cleanDay()
        fake.update {
            it.copy(cleanUpJoins = listOf("a", "b", "c", "d").mapIndexed { i, id -> CleanUpJoin(id, 30 + i) })
        }
        val world = world()
        world.onAction(WorldAction.Moved(world.riverTile()))
        world.onAction(WorldAction.Use)
        assertEquals("Thank you! The river is clean again. 5 of 5 joined.", world.ui.toast?.message)
        assertFalse(engine.polluted())
    }

    @Test
    fun aDisabledCleanUpSendsNothing() = runTest {
        polluted()
        human { it.copy(clock = Clock.at(9, 0), stamina = 2) }
        val world = world()
        world.onAction(WorldAction.Moved(world.riverTile()))
        assertEquals("Too tired", world.ui.inReach?.blocked?.label)
        world.onAction(WorldAction.Use)
        assertTrue(game.sent.none { it is Action.JoinCleanUp })
        assertEquals(ToastType.Warning, world.ui.toast?.type)
    }

    // ---- City prices, the night ----

    @Test
    fun theRentLineCarriesTheCityPricesTagWhileCostsRise() {
        assertTrue(engine.stallRentLine().startsWith("Stall rent ₱"), engine.stallRentLine())
        assertTrue(engine.stallRentLine().endsWith(" a night · City prices"))
        fake.update { it.copy(townLevel = TownLevel.TOWN) }
        assertTrue(engine.stallRentLine().endsWith(" a night"))
    }

    @Test
    fun thePlazaCardAndTheStallTabShowTheRent() = runTest {
        val world = world()
        world.onAction(WorldAction.OpenPhone)
        world.onAction(WorldAction.OpenPhoneApp(PhoneApp.Map))
        world.onAction(WorldAction.SelectMapPlace("Plaza"))
        val card = assertNotNull((world.ui.phone as PhoneSheet.MapApp).map.card)
        assertEquals(engine.stallRentLine(), card.rent)
        world.onAction(WorldAction.SelectMapPlace("Market"))
        assertNull((world.ui.phone as PhoneSheet.MapApp).map.card?.rent)
    }

    @Test
    fun theNightSaysAPainThatStartedOrEnded() {
        val lines = nightPainLines(listOf(GrowingPain.TRAFFIC), listOf(GrowingPain.POLLUTION))
        assertEquals(
            listOf(growingPainLine(GrowingPain.TRAFFIC, true), growingPainLine(GrowingPain.POLLUTION, false)),
            lines.map { it.label },
        )
        assertTrue(nightPainLines(emptyList(), emptyList()).isEmpty())
    }

    private companion object {
        val ORE_ROW_DOOR = Tile(11, 0)
        val BY_THE_DESK = Tile(6, 2)
    }
}
