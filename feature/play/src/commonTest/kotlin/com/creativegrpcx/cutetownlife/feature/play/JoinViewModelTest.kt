package com.creativegrpcx.cutetownlife.feature.play

import app.cash.turbine.test
import com.creativegrpcx.cutetownlife.core.data.JoinFailure
import com.creativegrpcx.cutetownlife.core.data.JoinState
import com.creativegrpcx.cutetownlife.core.data.JoinTarget
import com.creativegrpcx.cutetownlife.core.data.NearbyStatus
import com.creativegrpcx.cutetownlife.core.data.NearbyWorld
import com.creativegrpcx.cutetownlife.core.data.RunningGame
import com.creativegrpcx.cutetownlife.core.data.WelcomeKit
import com.creativegrpcx.cutetownlife.core.data.WorldPerson
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.RecentWorld
import com.creativegrpcx.cutetownlife.core.sim.Rejection
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Tool
import com.creativegrpcx.cutetownlife.core.testing.FakeServerGames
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
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

/** CTL-988: Join a game (D-1002) on the fake ServerGames. */
@OptIn(ExperimentalCoroutinesApi::class)
class JoinViewModelTest {
    @BeforeTest
    fun mainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun reset() = Dispatchers.resetMain()

    private fun nearby(
        id: String,
        name: String,
        status: NearbyStatus = NearbyStatus.Open,
        host: String = "Nhick",
        players: Int = 2,
    ) = NearbyWorld(id, name, host, "192.168.1.5", 4040, players, 4, status)

    private val open = nearby("w1", "Sampaguita")
    private val locked = nearby("w2", "Mango Hill", NearbyStatus.Password, host = "Ana")
    private val full = nearby("w3", "Full House", NearbyStatus.Full, players = 4)
    private val old = nearby("w4", "Old Town", NearbyStatus.NeedsVersion("0.2.0"))

    private fun TestScope.model(fake: FakeServerGames): JoinViewModel {
        val viewModel = JoinViewModel(fake, "0.1.0") { NOW }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
        return viewModel
    }

    private val JoinViewModel.ui get() = state.value

    private fun JoinViewModel.joinOpenGame() {
        onAction(JoinAction.SelectNearby("w1"))
        onAction(JoinAction.JoinSelected)
    }

    @Test
    fun theNearbyListFollowsDiscoveryAndStopsWhenTheScreenGoes() = runTest {
        val fake = FakeServerGames()
        val viewModel = JoinViewModel(fake, "0.1.0") { NOW }
        viewModel.state.test {
            assertTrue(expectMostRecentItem().nearby.isEmpty())
            assertEquals(1, fake.nearbyCollectors)
            fake.setNearby(listOf(open, locked))
            assertEquals(listOf("Sampaguita", "Mango Hill"), expectMostRecentItem().nearby.map { it.name })
            fake.setNearby(listOf(locked))
            assertEquals(listOf("Mango Hill"), expectMostRecentItem().nearby.map { it.name })
            cancelAndIgnoreRemainingEvents()
        }
        advanceTimeBy(6_000)
        assertEquals(0, fake.nearbyCollectors)
    }

    @Test
    fun nearbyRowsShowTheirTagsAndWhyTheyCantBeJoined() = runTest {
        val fake = FakeServerGames().also { it.setNearby(listOf(open, locked, full, old)) }
        val rows = model(fake).ui.nearby
        assertEquals(listOf(null, "Password", "Full", "Needs v0.2.0"), rows.map { it.tag })
        assertEquals("Nhick's game", rows[0].hostLine)
        assertEquals("2 of 4", rows[0].playersLine)
        assertEquals(listOf(true, true, false, false), rows.map { it.enabled })
        assertEquals("Full: 4 of 4 playing", rows[2].why)
        assertEquals("Needs v0.2.0: update the game", rows[3].why)
        assertNull(rows[0].why)
    }

    @Test
    fun joinNeedsAnEnabledRowPicked() = runTest {
        val fake = FakeServerGames().also { it.setNearby(listOf(open, full)) }
        val viewModel = model(fake)
        assertFalse(viewModel.ui.canJoin)
        viewModel.onAction(JoinAction.SelectNearby("w3"))
        assertFalse(viewModel.ui.canJoin)
        viewModel.onAction(JoinAction.SelectNearby("w1"))
        assertTrue(viewModel.ui.canJoin)
        assertTrue(viewModel.ui.nearby[0].selected)
        viewModel.onAction(JoinAction.JoinSelected)
        assertEquals(JoinTarget.Address("192.168.1.5", 4040, "w1"), fake.joins.single().first)
    }

    @Test
    fun theJoiningCardShowsEachStep() = runTest {
        val steps = listOf(JoinState.Reaching, JoinState.CheckingVersion, JoinState.Loading)
        steps.forEachIndexed { index, step ->
            val fake = FakeServerGames(joinStates = listOf(step)).also { it.setNearby(listOf(open)) }
            val viewModel = model(fake)
            viewModel.joinOpenGame()
            assertEquals(JoiningUi(index), viewModel.ui.joining)
            assertEquals((index + 1) / 4f, viewModel.ui.joining!!.fraction)
        }
        assertEquals(
            listOf("Reaching the game", "Same version", "Loading the village", "Your character"),
            JoinUiState.STEPS,
        )
    }

    @Test
    fun cancelStopsTheJoinAndShowsTheListAgain() = runTest {
        val fake = FakeServerGames(joinStates = listOf(JoinState.Reaching)).also { it.setNearby(listOf(open)) }
        val viewModel = model(fake)
        viewModel.joinOpenGame()
        assertNotNull(viewModel.ui.joining)
        viewModel.onAction(JoinAction.CancelJoin)
        assertNull(viewModel.ui.joining)
        assertNull(viewModel.ui.error)
    }

    private fun errorOf(why: JoinFailure, game: NearbyWorld = open): JoinErrorUi {
        var error: JoinErrorUi? = null
        runTest {
            val fake = FakeServerGames(joinStates = listOf(JoinState.Reaching, JoinState.Failed(why)))
            fake.setNearby(listOf(game))
            val viewModel = model(fake)
            viewModel.onAction(JoinAction.SelectNearby(game.worldId))
            viewModel.onAction(JoinAction.JoinSelected)
            assertNull(viewModel.ui.joining)
            error = viewModel.ui.error
        }
        return error!!
    }

    @Test
    fun eachFailureHasItsOwnSheet() {
        assertEquals(
            JoinErrorUi(
                "Can't reach the game",
                "Check the address and that you're on the same network as the host.",
                retry = true,
            ),
            errorOf(JoinFailure.CantReach),
        )
        assertEquals(
            JoinErrorUi("Sampaguita is full", "Try again when someone leaves.", false),
            errorOf(JoinFailure.Full),
        )
        assertEquals(
            JoinErrorUi("Different version", "Nhick's game is v0.2.0. Update, or ask the host.", false),
            errorOf(JoinFailure.OtherVersion("0.2.0")),
        )
        assertEquals(
            JoinErrorUi("That password isn't right", "Check it with the host and try again.", true),
            errorOf(JoinFailure.WrongPassword),
        )
        assertEquals(
            JoinErrorUi("Can't join", "The host has banned this device from Sampaguita.", false),
            errorOf(JoinFailure.Banned),
        )
    }

    @Test
    fun anAddressJoinNamesNoWorldInItsErrors() {
        assertEquals("The game is full", JoinUiState.errorFor(JoinFailure.Full, null, null).title)
        assertEquals(
            "The host's game is v0.2.0. Update, or ask the host.",
            JoinUiState.errorFor(JoinFailure.OtherVersion("v0.2.0"), null, null).message,
        )
        assertEquals(
            "The host has banned this device from the game.",
            JoinUiState.errorFor(JoinFailure.Banned, null, null).message,
        )
    }

    @Test
    fun aGameWithAPasswordAsksForItFirstAndRemembersIt() = runTest {
        val fake = FakeServerGames(joinStates = listOf(JoinState.Reaching)).also { it.setNearby(listOf(locked)) }
        val viewModel = model(fake)
        viewModel.onAction(JoinAction.SelectNearby("w2"))
        viewModel.onAction(JoinAction.JoinSelected)
        assertTrue(fake.joins.isEmpty())
        val sheet = viewModel.ui.password!!
        assertEquals("Ana set a password", sheet.title)
        assertTrue(sheet.remember)
        assertFalse(sheet.canJoin)

        viewModel.onAction(JoinAction.SetPassword("man go"))
        assertEquals("mango", viewModel.ui.password!!.text)
        viewModel.onAction(JoinAction.SubmitPassword)
        assertEquals(JoinTarget.Address("192.168.1.5", 4040, "w2") to "mango", fake.joins.single())
        assertEquals(listOf(true), fake.remembers)
        assertNull(viewModel.ui.password)
    }

    @Test
    fun rememberCanBeSwitchedOffAndCancelClosesTheSheet() = runTest {
        val fake = FakeServerGames(joinStates = listOf(JoinState.Reaching)).also { it.setNearby(listOf(locked)) }
        val viewModel = model(fake)
        viewModel.onAction(JoinAction.SelectNearby("w2"))
        viewModel.onAction(JoinAction.JoinSelected)
        viewModel.onAction(JoinAction.CancelPassword)
        assertNull(viewModel.ui.password)

        viewModel.onAction(JoinAction.JoinSelected)
        viewModel.onAction(JoinAction.SetRemember(false))
        viewModel.onAction(JoinAction.SetPassword("mango"))
        viewModel.onAction(JoinAction.SubmitPassword)
        assertEquals(listOf(false), fake.remembers)
    }

    @Test
    fun aJoinThatNeedsAPasswordOpensTheSheetForIt() = runTest {
        val fake = FakeServerGames(joinStates = listOf(JoinState.Reaching, JoinState.Failed(JoinFailure.NeedsPassword)))
        val viewModel = model(fake)
        viewModel.onAction(JoinAction.OpenAddress)
        viewModel.onAction(JoinAction.SetAddressHost("192.168.1.9"))
        viewModel.onAction(JoinAction.JoinAddress)
        assertNull(viewModel.ui.error)
        assertEquals("The host set a password", viewModel.ui.password!!.title)

        fake.joinStates = listOf(JoinState.Reaching)
        viewModel.onAction(JoinAction.SetPassword("secret"))
        viewModel.onAction(JoinAction.SubmitPassword)
        assertEquals(JoinTarget.Address("192.168.1.9", 4040) to "secret", fake.joins.last())
    }

    @Test
    fun tryAgainJoinsAgainAndAWrongPasswordAsksAgain() = runTest {
        val fake = FakeServerGames(joinStates = listOf(JoinState.Failed(JoinFailure.CantReach)))
        fake.setNearby(listOf(open))
        val viewModel = model(fake)
        viewModel.joinOpenGame()
        assertNotNull(viewModel.ui.error)

        fake.joinStates = listOf(JoinState.Reaching, JoinState.InWorld())
        viewModel.onAction(JoinAction.TryAgain)
        assertEquals(2, fake.joins.size)
        assertEquals(fake.joins[0], fake.joins[1])
        assertNull(viewModel.ui.error)
        assertEquals(PlayDestination.World(RunningGame.SERVER_SLOT), viewModel.ui.destination)

        fake.joinStates = listOf(JoinState.Failed(JoinFailure.WrongPassword))
        viewModel.onAction(JoinAction.Navigated)
        viewModel.joinOpenGame()
        assertEquals("That password isn't right", viewModel.ui.error!!.title)
        viewModel.onAction(JoinAction.TryAgain)
        assertNull(viewModel.ui.error)
        assertEquals("Nhick set a password", viewModel.ui.password!!.title)
    }

    @Test
    fun theAddressSheetChecksThePortAndJoinsTheAddress() = runTest {
        val fake = FakeServerGames(joinStates = listOf(JoinState.Reaching))
        val viewModel = model(fake)
        viewModel.onAction(JoinAction.OpenAddress)
        assertEquals("4040", viewModel.ui.address!!.port)
        assertFalse(viewModel.ui.address!!.canJoin)

        viewModel.onAction(JoinAction.SetAddressHost("play.example.org"))
        assertTrue(viewModel.ui.address!!.canJoin)
        viewModel.onAction(JoinAction.SetAddressPort("99999"))
        assertEquals(JoinUiState.PORT_ERROR, viewModel.ui.address!!.portError)
        assertFalse(viewModel.ui.address!!.canJoin)
        viewModel.onAction(JoinAction.JoinAddress)
        assertTrue(fake.joins.isEmpty())
        viewModel.onAction(JoinAction.SetAddressPort("50a5b0"))
        assertEquals("5050", viewModel.ui.address!!.port)
        assertNull(viewModel.ui.address!!.portError)

        viewModel.onAction(JoinAction.JoinAddress)
        assertEquals(JoinTarget.Address("play.example.org", 5050, null), fake.joins.single().first)
        assertNull(viewModel.ui.address)
        assertNotNull(viewModel.ui.joining)
    }

    @Test
    fun aFirstVisitGoesToTheCreatorAndOnceMadeIntoTheWorld() = runTest {
        val visit = JoinState.FirstVisit(
            worldName = "Sampaguita",
            date = GameDate(14),
            players = 2,
            maxPlayers = 4,
            residents = 12,
            hostName = "Nhick",
            people = listOf(
                WorldPerson("Nhick", Role.FARMER, isHost = true, ai = false),
                WorldPerson("Rosa", Role.BUTCHER, isHost = false, ai = true),
            ),
        )
        val fake = FakeServerGames(joinStates = listOf(JoinState.Reaching, visit, JoinState.InWorld()))
        fake.setNearby(listOf(open))
        val viewModel = model(fake)
        viewModel.joinOpenGame()

        val card = viewModel.ui.firstVisit!!
        assertNull(viewModel.ui.joining)
        assertEquals("Welcome to Sampaguita", card.title)
        assertEquals("Year 1 · Dry 14", card.dateLine)
        assertEquals("12 residents · 2 of 4 players", card.sizeLine)
        assertEquals(
            listOf(PersonRowUi("Nhick", "Farmer", "Host"), PersonRowUi("Rosa", "Butcher", "AI neighbour")),
            card.people,
        )

        viewModel.onAction(JoinAction.MakeCharacter)
        assertEquals(PlayDestination.MakeCharacter, viewModel.ui.destination)
        viewModel.onAction(JoinAction.Navigated)
        assertNotNull(viewModel.ui.firstVisit)

        // The creator (feature:setup) makes the character; the join goes on in the ViewModel's scope.
        assertNull(fake.makeCharacter("Mara", Role.VENDOR, listOf("body/1")))
        advanceUntilIdle()
        assertNull(viewModel.ui.firstVisit)
        assertEquals(PlayDestination.World(RunningGame.SERVER_SLOT), viewModel.ui.destination)
    }

    @Test
    fun aRefusedCharacterKeepsTheFirstVisit() = runTest {
        val visit = JoinState.FirstVisit("Sampaguita", GameDate(1), 1, 4, 10)
        val fake = FakeServerGames(joinStates = listOf(visit, JoinState.InWorld()))
        fake.setNearby(listOf(open))
        val viewModel = model(fake)
        viewModel.joinOpenGame()
        fake.characterRefusal = Rejection.WorldFull(4)
        assertNotNull(fake.makeCharacter("Mara", Role.VENDOR, emptyList()))
        advanceUntilIdle()
        assertNotNull(viewModel.ui.firstVisit)
        assertNull(viewModel.ui.destination)
    }

    @Test
    fun backFromAFirstVisitLeavesTheJoin() = runTest {
        val visit = JoinState.FirstVisit("Sampaguita", GameDate(1), 1, 4, 10)
        val fake = FakeServerGames(joinStates = listOf(visit, JoinState.InWorld()))
        fake.setNearby(listOf(open))
        val viewModel = model(fake)
        viewModel.joinOpenGame()
        viewModel.onAction(JoinAction.Back)
        assertNull(viewModel.ui.firstVisit)
        assertEquals(PlayDestination.Back, viewModel.ui.destination)
    }

    @Test
    fun aCharacterMadeAfterDayOneSeesTheWelcomeKitBeforeTheWorld() = runTest {
        val kit = WelcomeKit(
            day = 30,
            role = Role.FARMER,
            cash = 1_500,
            grant = 1_000,
            goods = mapOf("tomato_seed" to 5),
            tools = listOf(Tool.WATERING_CAN, Tool.HOE),
            plots = 4,
            animals = 0,
        )
        val fake = FakeServerGames(joinStates = listOf(JoinState.Reaching, JoinState.InWorld(kit)))
        fake.setNearby(listOf(open))
        val viewModel = model(fake)
        viewModel.joinOpenGame()

        val card = viewModel.ui.kit!!
        assertNull(viewModel.ui.destination)
        assertEquals("Welcome to Sampaguita", card.title)
        assertEquals(
            listOf(
                KitLineUi("Role", "Farmer"),
                KitLineUi("Join grant", "₱1,000"),
                KitLineUi("Cash", "₱1,500"),
                KitLineUi("In your bag", "Tomato seed × 5"),
                KitLineUi("Tools", "Watering can, Hoe"),
                KitLineUi("Plots", "4"),
            ),
            card.lines,
        )
        assertEquals("Grandma Pilar will show you around.", card.note)

        viewModel.onAction(JoinAction.StartPlaying)
        assertNull(viewModel.ui.kit)
        assertEquals(PlayDestination.World(RunningGame.SERVER_SLOT), viewModel.ui.destination)
    }

    @Test
    fun recentWorldsListTheCharacterAndWhenTheyWerePlayed() = runTest {
        val fake = FakeServerGames(joinStates = listOf(JoinState.Reaching))
        fake.setRecent(
            listOf(
                RecentWorld(
                    worldId = "w9",
                    worldName = "Bagong Nayon",
                    hostName = "Nhick",
                    address = "10.0.0.7",
                    port = 5000,
                    characterName = "Mara",
                    role = "VENDOR",
                    date = GameDate(14),
                    lastPlayedMillis = NOW - DAY - 1_000,
                ),
            ),
        )
        val viewModel = model(fake)
        val row = viewModel.ui.recent.single()
        assertEquals("Bagong Nayon", row.name)
        assertEquals("Mara (Vendor) · Dry 14", row.line)
        assertEquals("Yesterday", row.playedLine)

        viewModel.onAction(JoinAction.JoinRecent("w9"))
        assertEquals(JoinTarget.Address("10.0.0.7", 5000, "w9"), fake.joins.single().first)
        assertNotNull(viewModel.ui.joining)
    }

    @Test
    fun aRecentWorldThatFailsShowsAnErrorLikeAnyJoin() = runTest {
        val fake = FakeServerGames(joinStates = listOf(JoinState.Failed(JoinFailure.CantReach)))
        fake.setRecent(
            listOf(RecentWorld("w9", "Bagong Nayon", "Nhick", "10.0.0.7", 5000, "Mara", null, GameDate(3), NOW)),
        )
        val viewModel = model(fake)
        assertEquals("Mara · Dry 3", viewModel.ui.recent.single().line)
        viewModel.onAction(JoinAction.JoinRecent("w9"))
        assertEquals("Can't reach the game", viewModel.ui.error!!.title)
    }

    @Test
    fun lastPlayedReadsTodayYesterdayAndDaysAgo() {
        assertEquals("Today", JoinUiState.playedLine(NOW - 1_000, NOW))
        assertEquals("Yesterday", JoinUiState.playedLine(NOW - DAY, NOW))
        assertEquals("3 days ago", JoinUiState.playedLine(NOW - 3 * DAY - 5, NOW))
        assertEquals("Today", JoinUiState.playedLine(NOW + 5, NOW))
    }

    @Test
    fun theVersionLineIsTheGamesOwn() = runTest {
        assertEquals("Everyone needs the same game version (v0.1.0)", model(FakeServerGames()).ui.versionLine)
    }

    private companion object {
        const val DAY = 24L * 60 * 60 * 1000
        const val NOW = 10 * DAY
    }
}
