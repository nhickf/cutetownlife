package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.creativegrpcx.cutetownlife.core.data.GameRepository
import com.creativegrpcx.cutetownlife.core.data.NeighborStep
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.render.PixelPoint
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Batch
import com.creativegrpcx.cutetownlife.core.sim.BoardOrder
import com.creativegrpcx.cutetownlife.core.sim.Contract
import com.creativegrpcx.cutetownlife.core.sim.FishingSpot
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.OrderSide
import com.creativegrpcx.cutetownlife.core.sim.Outcome
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Stall
import com.creativegrpcx.cutetownlife.core.sim.StallListing
import com.creativegrpcx.cutetownlife.core.sim.Tier
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
import java.io.File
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
import org.jetbrains.skia.EncodedImageFormat

/**
 * CTL-877 through the world screen on the real village: a neighbour at its stall is in the state at the game's clock,
 * a tap or the button talks to them (no hearts, no gift, nothing sent to the engine), the box holds walking, Their
 * orders opens the phone's Market board on its Orders tab, and neighbours never block the player's walk. The last test
 * renders the plaza with neighbours at their stalls headlessly (the screenshots come from the same state).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class NeighbourWorldTest {
    @BeforeTest
    fun mainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun reset() = Dispatchers.resetMain()

    private class Recording(private val fake: FakeGameRepository) : GameRepository by fake {
        val sent = mutableListOf<Action>()

        override suspend fun act(action: Action): Outcome? {
            sent += action
            return fake.act(action)
        }
    }

    private val fake = FakeGameRepository()
    private val game = Recording(fake)
    private val village = RealMaps.map("village-v1")

    private fun stallOf(state: GameState, id: String) = state.copy(
        players = state.players.map {
            if (it.id != id) {
                it
            } else {
                it.copy(
                    stall = Stall(
                        listOf(StallListing("tomato", listOf(Batch(5, GameDate.FIRST)), Tier.FAIR, Clock.at(5, 0))),
                    ),
                )
            }
        },
    )

    private fun TestScope.world(): WorldViewModel {
        val viewModel = WorldViewModel(slot = 1, game = game, resources = RealMaps)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
        return viewModel
    }

    private val WorldViewModel.ui get() = state.value

    /** A day on which the vendor (p2) stocked its stall at 05:00 and the fisher (p5) casts at the pond until 08:00. */
    private suspend fun vendorAtItsStall() {
        fake.open(1)
        fake.update { stallOf(it, "p2") }
        fake.updateSteps(
            listOf(
                NeighborStep("p2", Clock.at(5, 0), Clock.at(5, 10), Action.StockStall("tomato", 5, Tier.FAIR)),
                NeighborStep("p2", Clock.at(5, 10), Clock.at(5, 10), Action.Sleep),
                NeighborStep("p5", Clock.at(5, 0), Clock.at(8, 0), Action.Cast(FishingSpot.POND)),
                NeighborStep("p5", Clock.at(8, 0), Clock.at(8, 0), Action.Sleep),
            ),
        )
        fake.act(Action.Wait(180))
        game.sent.clear()
    }

    private val stallTile get() = village.tileAt(village.spawns.getValue("nb-stall-1"))

    @Test
    fun aNeighbourAtItsStallIsInTheStateAtTheGamesClock() = runTest {
        vendorAtItsStall()
        val vm = world()
        val vendor = vm.ui.neighbours.first { it.playerId == "p2" }
        assertEquals(village.spawns.getValue("nb-stall-1"), vendor.at)
        assertEquals("stall", vendor.place)
        assertEquals("p5", vm.ui.neighbours.first { it.place == "pond" }.playerId)
        assertTrue(vm.ui.neighbours.all { it.at != null }, "the state holds those drawn on this map")
    }

    @Test
    fun besideANeighbourTheButtonTalksAndNothingGoesToTheEngine() = runTest {
        vendorAtItsStall()
        val vm = world()
        vm.onAction(WorldAction.Moved(Tile(stallTile.x, stallTile.y + 1)))
        game.sent.clear()
        assertEquals(Verb.Talk, vm.ui.inReach?.verb)
        vm.onAction(WorldAction.Use)
        val talk = assertNotNull(vm.ui.neighbourTalk)
        assertEquals("Vendor 2", talk.name)
        assertEquals("Vendor", talk.role)
        assertTrue(talk.line.startsWith("Selling tomato today, ₱"), talk.line)
        assertNull(vm.ui.talk, "no villager box: no hearts, no gift")
        assertTrue(vm.ui.holdsWalking, "walking waits while the box is open")
        assertTrue(game.sent.isEmpty(), "nothing is sent: ${game.sent}")
        vm.onAction(WorldAction.CloseSheet)
        assertNull(vm.ui.neighbourTalk)
        assertFalse(vm.ui.holdsWalking)
    }

    @Test
    fun aTapOnANeighbourBesideYouTalksToThem() = runTest {
        vendorAtItsStall()
        val vm = world()
        vm.onAction(WorldAction.Moved(Tile(stallTile.x, stallTile.y + 1)))
        vm.onAction(WorldAction.UseAt(stallTile))
        assertEquals("p2", vm.ui.neighbourTalk?.playerId)
    }

    @Test
    fun aNeighbourOutOfReachIsNotTalkedTo() = runTest {
        vendorAtItsStall()
        val vm = world()
        assertTrue(vm.ui.inReach?.verb != Verb.Talk)
        vm.onAction(WorldAction.UseAt(stallTile))
        assertNull(vm.ui.neighbourTalk)
    }

    @Test
    fun theirOrdersOpensTheMarketBoardAppOnItsOrdersTab() = runTest {
        vendorAtItsStall()
        fake.update { it.copy(board = listOf(BoardOrder(1, "p2", OrderSide.SELL, "tomato", 5, 30, lastDay = 4))) }
        val vm = world()
        vm.onAction(WorldAction.Moved(Tile(stallTile.x, stallTile.y + 1)))
        vm.onAction(WorldAction.Use)
        assertEquals(NeighbourButton.Orders, vm.ui.neighbourTalk?.button)
        vm.onAction(WorldAction.OpenNeighbourOrders)
        val app = vm.ui.phone as PhoneSheet.MarketApp
        assertEquals(PhoneMarketTab.Orders, app.market.tab)
        assertNull(vm.ui.neighbourTalk, "the box closes behind the phone")
    }

    @Test
    fun aContractOfferAloneToastsWhereItIsPosted() = runTest {
        vendorAtItsStall()
        val offer = Contract(1, "p2", OrderSide.BUY, "tomato", 6, 30, days = 14, startsIn = 1, offeredOn = 1)
        fake.update { it.copy(contracts = listOf(offer)) }
        val vm = world()
        vm.onAction(WorldAction.Moved(Tile(stallTile.x, stallTile.y + 1)))
        vm.onAction(WorldAction.Use)
        assertEquals(NeighbourButton.Offer, vm.ui.neighbourTalk?.button)
        vm.onAction(WorldAction.ShowNeighbourOffer)
        assertEquals("Their contract offer is on the Village Hall board.", vm.ui.toast?.message)
    }

    @Test
    fun neighboursDoNotBlockThePlayersWalk() {
        // Walking reads only the collision grid and the planted plots: the tile under a neighbour stays walkable.
        val grid = RealMaps.grid(village)
        val start = village.tileAt(village.spawns.getValue("player-start"))
        val noOne = assertNotNull(findPath(grid, start, stallTile))
        assertTrue(grid.isWalkable(stallTile))
        assertEquals(noOne, findPath(grid, start, stallTile), "the same walk with a neighbour standing there")
        val things = village.neighbourThings(
            listOf(
                NeighbourUi(
                    "p2", "Vendor 2", Role.VENDOR, 0, "stall", village.id, village.spawns.getValue("nb-stall-1"),
                    com.creativegrpcx.cutetownlife.core.render.CharacterFacing.Down, false,
                    Activity(
                        ActivityKind.SELLING,
                    ),
                ),
            ),
        )
        assertEquals(1, things.size)
        assertFalse(things.single().rect.let { rect -> village.collision.any { it.intersects(rect) } })
    }

    @Test
    fun theWorldRendersTheNeighboursAtTheirStallsHeadlessly() {
        val state = stallOf(GameState.newSolo(seed = 3, role = Role.FARMER), "p2")
        val steps = listOf(
            NeighborStep("p2", Clock.at(5, 0), Clock.at(5, 10), Action.StockStall("tomato", 5, Tier.FAIR)),
            NeighborStep("p2", Clock.at(5, 10), Clock.at(5, 10), Action.Sleep),
            NeighborStep("p5", Clock.at(5, 0), Clock.at(8, 0), Action.Cast(FishingSpot.POND)),
        )
        val places = NeighbourPlaces(village, RealMaps.grid(village))
        val grid = RealMaps.grid(village)
        val drawn = neighboursAt(state, steps, places, village, grid, Clock.at(8, 0)).filter { it.at != null }
        assertEquals(2, drawn.size)
        val start = village.spawns.getValue("nb-stall-1")
        val plaza = WorldUiState(
            loading = false,
            hud = HudUi("08:00", false, "Dry 1 · Mon", WeatherIcon.Clear, "₱1,000", 100, 100),
            map = village,
            arrival = Arrival(village.id, PixelPoint(start.x - 16, start.y + 32), 1),
            neighbours = drawn,
        )
        fun render(state: WorldUiState): ByteArray =
            ImageComposeScene(width = 915, height = 412, density = Density(1f)) {
                CuteTownTheme { WorldScreen(state, {}) }
            }.use {
                it.render(0L)
                it.render(600_000_000L).encodeToData(EncodedImageFormat.PNG)!!.bytes
            }
        val withThem = render(plaza)
        val without = render(plaza.copy(neighbours = emptyList()))
        assertTrue(withThem.isNotEmpty())
        assertFalse(withThem.contentEquals(without), "the neighbours are on the screen")
        File("build/neighbour-render").apply { mkdirs() }.resolve("plaza-0800.png").writeBytes(withThem)
    }
}
