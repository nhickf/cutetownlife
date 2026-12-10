package com.creativegrpcx.cutetownlife.feature.play

import app.cash.turbine.test
import com.creativegrpcx.cutetownlife.core.data.HostReach
import com.creativegrpcx.cutetownlife.core.data.HostResult
import com.creativegrpcx.cutetownlife.core.data.HostSetup
import com.creativegrpcx.cutetownlife.core.data.HostTimer
import com.creativegrpcx.cutetownlife.core.data.HostedGame
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
import com.creativegrpcx.cutetownlife.core.testing.FakeSavesRepository
import com.creativegrpcx.cutetownlife.core.testing.FakeServerGames
import com.creativegrpcx.cutetownlife.core.testing.testCard
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

@OptIn(ExperimentalCoroutinesApi::class)
class PlayViewModelsTest {
    @BeforeTest
    fun mainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun reset() = Dispatchers.resetMain()

    private val hosted = HostedGame(
        worldId = "w1",
        worldName = "Bagong Nayon",
        joinLink = "ctl://join?h=127.0.0.1&p=4040&w=w1&v=0.1.0",
        port = 4040,
        who = HostReach.WIFI,
        password = null,
        timer = HostTimer.OFF,
        maxPlayers = 4,
        players = emptyList(),
        banned = emptyList(),
    )

    @Test
    fun playTogetherOpensHostOrJoin() = runTest {
        val viewModel = PlayTogetherViewModel(HostPlatform.Android)
        viewModel.state.test {
            assertTrue(awaitItem().canHost)
            viewModel.onAction(PlayTogetherAction.Host)
            assertEquals(PlayDestination.HostSetup, awaitItem().destination)
            viewModel.onAction(PlayTogetherAction.Navigated)
            assertNull(awaitItem().destination)
            viewModel.onAction(PlayTogetherAction.Join)
            assertEquals(PlayDestination.Join, awaitItem().destination)
        }
    }

    @Test
    fun onIosTheHostCardIsDisabledWithTheReason() = runTest {
        val viewModel = PlayTogetherViewModel(HostPlatform.Ios)
        val state = viewModel.state.value
        assertFalse(state.canHost)
        assertEquals("iPhone and iPad can join. Host on Android or a PC.", state.hostLine)
        viewModel.onAction(PlayTogetherAction.Host)
        assertNull(viewModel.state.value.destination)
        viewModel.onAction(PlayTogetherAction.Join)
        assertEquals(PlayDestination.Join, viewModel.state.value.destination)
    }

    @Test
    fun theVersionLineNamesTheVersion() {
        assertEquals(
            "Everyone needs the same game version (v0.1.0)",
            PlayTogetherUiState.versionLine("0.1.0"),
        )
        assertEquals(
            "Up to 4 players on a phone, 8 on a PC",
            PlayTogetherViewModel(HostPlatform.Pc).state.value.hostLine,
        )
    }

    @Test
    fun aPhoneOffersTwoToFourPlayersAndAPcTwoToEight() = runTest {
        val saves = FakeSavesRepository(mapOf(1 to testCard()))
        val phone = HostSetupViewModel(null, FakeGameRepository(), saves, FakeServerGames(), HostPlatform.Android)
        phone.state.test {
            val state = expectMostRecentItem()
            assertEquals(listOf(2, 3, 4), state.playerChoices)
            assertEquals(4, state.maxPlayers)
        }
        val pc = HostSetupViewModel(null, FakeGameRepository(), saves, FakeServerGames(), HostPlatform.Pc)
        pc.state.test {
            assertEquals((2..8).toList(), expectMostRecentItem().playerChoices)
            pc.onAction(HostSetupAction.SetPlayers(7))
            assertEquals(7, expectMostRecentItem().maxPlayers)
            pc.onAction(HostSetupAction.SetPlayers(9))
            assertEquals(7, pc.state.value.maxPlayers)
        }
    }

    @Test
    fun theWorldsAreTheSavesWithTheLastOnePicked() = runTest {
        val saves = FakeSavesRepository(
            mapOf(1 to testCard(), 3 to testCard(name = "Mara", village = "Sampaguita", date = GameDate(9))),
            last = 3,
        )
        val viewModel = HostSetupViewModel(null, FakeGameRepository(), saves, FakeServerGames(), HostPlatform.Android)
        viewModel.state.test {
            val state = expectMostRecentItem()
            assertEquals(listOf(1, 3), state.worlds.map { it.slot })
            assertEquals("Sampaguita", state.worlds[1].village)
            assertEquals(3, state.selected)
            assertTrue(state.canMakeWorld)
            viewModel.onAction(HostSetupAction.SelectWorld(1))
            assertEquals(1, expectMostRecentItem().selected)
        }
    }

    @Test
    fun theChoicesChangeTheSetup() = runTest {
        val saves = FakeSavesRepository(mapOf(1 to testCard()))
        val viewModel = HostSetupViewModel(null, FakeGameRepository(), saves, FakeServerGames(), HostPlatform.Android)
        viewModel.state.test {
            viewModel.onAction(HostSetupAction.SetTimer(HostTimer.TWENTY))
            viewModel.onAction(HostSetupAction.SetWho(HostReach.ADDRESS))
            viewModel.onAction(HostSetupAction.SetPlayers(3))
            val state = expectMostRecentItem()
            assertEquals(HostTimer.TWENTY, state.timer)
            assertEquals(HostSetupUiState.TIMER_ON_LINE, state.timerLine)
            assertEquals(HostReach.ADDRESS, state.who)
            assertEquals(HostSetupUiState.ADDRESS_LINE, state.whoLine)
            assertEquals(3, state.maxPlayers)
        }
    }

    @Test
    fun aPasswordIsOneToSixteenCharacters() = runTest {
        val saves = FakeSavesRepository(mapOf(1 to testCard()))
        val viewModel = HostSetupViewModel(null, FakeGameRepository(), saves, FakeServerGames(), HostPlatform.Android)
        viewModel.state.test {
            assertNull(expectMostRecentItem().passwordError)
            viewModel.onAction(HostSetupAction.SetPassword("a".repeat(17)))
            val long = expectMostRecentItem()
            assertEquals("At most 16 characters", long.passwordError)
            assertFalse(long.canStart)
            viewModel.onAction(HostSetupAction.SetPassword("mango 12"))
            val good = expectMostRecentItem()
            assertEquals("mango12", good.password)
            assertNull(good.passwordError)
            assertTrue(good.canStart)
        }
    }

    @Test
    fun startHostingSendsTheSetupAndOpensTheHostingScreen() = runTest {
        val saves = FakeSavesRepository(mapOf(2 to testCard()))
        val servers = FakeServerGames(hostResult = HostResult.Hosting(hosted))
        val viewModel = HostSetupViewModel(null, FakeGameRepository(), saves, servers, HostPlatform.Pc)
        viewModel.state.test {
            viewModel.onAction(HostSetupAction.SetPlayers(6))
            viewModel.onAction(HostSetupAction.SetTimer(HostTimer.TEN))
            viewModel.onAction(HostSetupAction.SetWho(HostReach.ADDRESS))
            viewModel.onAction(HostSetupAction.SetPassword("kalamansi"))
            viewModel.onAction(HostSetupAction.StartHosting)
            assertEquals(PlayDestination.Hosting(2), expectMostRecentItem().destination)
        }
        assertEquals(
            listOf(
                2 to HostSetup(maxPlayers = 6, timer = HostTimer.TEN, who = HostReach.ADDRESS, password = "kalamansi"),
            ),
            servers.hostCalls,
        )
    }

    @Test
    fun noPasswordHostsWithoutOne() = runTest {
        val saves = FakeSavesRepository(mapOf(1 to testCard()))
        val servers = FakeServerGames(hostResult = HostResult.Hosting(hosted))
        val viewModel = HostSetupViewModel(null, FakeGameRepository(), saves, servers, HostPlatform.Android)
        viewModel.state.test {
            viewModel.onAction(HostSetupAction.StartHosting)
            expectMostRecentItem()
        }
        assertNull(servers.hostCalls.single().second.password)
    }

    @Test
    fun aSlotThatWontOpenIsAToast() = runTest {
        val saves = FakeSavesRepository(mapOf(1 to testCard()))
        val servers = FakeServerGames(hostResult = HostResult.Failed("the save in slot 1 doesn't load"))
        val viewModel = HostSetupViewModel(null, FakeGameRepository(), saves, servers, HostPlatform.Android)
        viewModel.state.test {
            viewModel.onAction(HostSetupAction.StartHosting)
            val state = expectMostRecentItem()
            assertEquals("Can't host: the save in slot 1 doesn't load", state.message)
            assertNull(state.destination)
            viewModel.onAction(HostSetupAction.DismissMessage)
            assertNull(expectMostRecentItem().message)
        }
    }

    @Test
    fun newWorldCreatesInTheFirstEmptySlotAndComesBackPicked() = runTest {
        val saves = FakeSavesRepository(mapOf(1 to testCard()))
        val game = FakeGameRepository(saves)
        val viewModel = HostSetupViewModel(null, game, saves, FakeServerGames(), HostPlatform.Android)
        viewModel.state.test {
            viewModel.onAction(HostSetupAction.NewWorld)
            assertEquals(PlayDestination.CreateWorld(2), expectMostRecentItem().destination)
        }
        // Back from character creation, the host setup opens with the new world picked.
        saves.fill(2, testCard(village = "Sampaguita"))
        val back = HostSetupViewModel(2, game, saves, FakeServerGames(), HostPlatform.Android)
        back.state.test { assertEquals(2, expectMostRecentItem().selected) }
    }

    @Test
    fun withEverySlotFullNewWorldSaysSo() = runTest {
        val saves = FakeSavesRepository((1..3).associateWith { testCard() })
        val viewModel = HostSetupViewModel(null, FakeGameRepository(), saves, FakeServerGames(), HostPlatform.Android)
        viewModel.state.test {
            assertFalse(expectMostRecentItem().canMakeWorld)
            viewModel.onAction(HostSetupAction.NewWorld)
            val state = expectMostRecentItem()
            assertEquals(HostSetupUiState.SLOTS_FULL_LINE, state.message)
            assertNull(state.destination)
        }
    }

    @Test
    fun worldRulesOpenTheWorldThenSettingsAndBackClosesIt() = runTest {
        val saves = FakeSavesRepository(mapOf(1 to testCard()))
        val game = FakeGameRepository(saves)
        val viewModel = HostSetupViewModel(null, game, saves, FakeServerGames(), HostPlatform.Android)
        viewModel.state.test {
            viewModel.onAction(HostSetupAction.EditRules)
            assertEquals(PlayDestination.WorldRules, expectMostRecentItem().destination)
            assertEquals(listOf(1), game.opened)
            viewModel.onAction(HostSetupAction.Navigated)
            viewModel.onAction(HostSetupAction.Back)
            assertEquals(PlayDestination.Back, expectMostRecentItem().destination)
        }
        assertEquals(1, game.closes)
        assertNull(game.game.value)
    }

    @Test
    fun withoutAWorldNothingStarts() = runTest {
        val servers = FakeServerGames()
        val viewModel = HostSetupViewModel(null, FakeGameRepository(), FakeSavesRepository(), servers, HostPlatform.Pc)
        viewModel.state.test {
            val state = expectMostRecentItem()
            assertTrue(state.worlds.isEmpty())
            assertNull(state.selected)
            assertFalse(state.canStart)
            viewModel.onAction(HostSetupAction.StartHosting)
            viewModel.onAction(HostSetupAction.EditRules)
            assertEquals(HostSetupUiState.PICK_A_WORLD, expectMostRecentItem().message)
        }
        assertTrue(servers.hostCalls.isEmpty())
    }

    @Test
    fun hostingShowsTheWorldAndStopsHosting() = runTest {
        val servers = FakeServerGames()
        servers.setHosted(hosted)
        val viewModel = HostingViewModel(2, servers)
        viewModel.state.test {
            val state = expectMostRecentItem()
            assertEquals("Wi-Fi · port 4040 · No password", state.reachLine)
            assertEquals("Players (0 of 4)", state.playersLine)
            viewModel.onAction(HostingAction.Play)
            assertEquals(PlayDestination.World(2), expectMostRecentItem().destination)
            viewModel.onAction(HostingAction.Navigated)
            viewModel.onAction(HostingAction.StopHosting)
            assertEquals(PlayDestination.Title, expectMostRecentItem().destination)
        }
        assertEquals(1, servers.stopped)
    }
}
