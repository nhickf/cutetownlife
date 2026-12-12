package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.render.PixelPoint
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.sim.Batch
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Stall
import com.creativegrpcx.cutetownlife.core.sim.StallListing
import com.creativegrpcx.cutetownlife.core.sim.Tier
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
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
 * The phone's Map (CTL-820, D-202) on TestMaps' village: the start at (1, 2), the Market's door at (2, 0), the
 * Cooperative's at (9, 0), the plaza (7..8, 4), your farm (12..17, 2) behind the wall at column 10 (rows 0..4).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class PhoneMapViewModelTest {
    @BeforeTest
    fun mainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun reset() = Dispatchers.resetMain()

    private val game = FakeGameRepository()

    private fun TestScope.world(): WorldViewModel {
        val viewModel = WorldViewModel(slot = 1, game = game, resources = TestMaps)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
        return viewModel
    }

    private val WorldViewModel.ui get() = state.value

    private val WorldViewModel.map get() = (ui.phone as PhoneSheet.MapApp).map

    private fun human(change: (Player) -> Player) = game.update { s ->
        s.copy(players = s.players.map { if (it.human) change(it) else it })
    }

    private fun WorldViewModel.openMap() {
        onAction(WorldAction.OpenPhone)
        onAction(WorldAction.OpenPhoneApp(PhoneApp.Map))
    }

    @Test
    fun theMapOpensWithThePlacesYouAndTheHint() = runTest {
        val world = world()
        world.openMap()

        assertEquals(listOf("Market", "Cooperative", "Plaza", "River", "Your farm"), world.map.places.map { it.name })
        assertEquals(PlaceKind.Field, world.map.places.last().kind)
        assertEquals(320 to 96, world.map.width to world.map.height)
        assertEquals(PixelPoint(24, 40), world.map.you, "the middle of the start tile (1, 2)")
        assertEquals("Tap a place for its hours.", world.map.hint)
        assertNull(world.map.card)
        assertNull(world.ui.toast)

        world.onAction(WorldAction.Back)
        assertTrue(world.ui.phone is PhoneSheet.Home, "Back goes to the home")
    }

    @Test
    fun theMarketsHoursAndTheWalk() = runTest {
        val world = world()
        world.openMap()
        world.onAction(WorldAction.SelectMapPlace("Market"))

        // 05:00: the market is open until 10:00; its door is 3 tiles from the start, one minute at 6 tiles a minute.
        assertEquals(
            PlaceCard("Market", "Market · open 5:00 to 10:00", walk = "1 min walk"),
            world.map.card,
        )
        assertEquals("Market", world.map.selected)
        assertNull(world.map.hint)

        human { it.copy(clock = Clock.at(11, 0)) }
        assertEquals("Market · Closed now · opens 5:00 tomorrow", world.map.card?.title)
    }

    @Test
    fun aClosedPlaceSaysWhenItOpens() = runTest {
        val world = world()
        world.openMap()
        world.onAction(WorldAction.SelectMapPlace("Cooperative"))
        // 05:00: the cooperative opens at 08:00 (the engine's cooperativeOpens).
        assertEquals("Cooperative · Closed now · opens 8:00", world.map.card?.title)

        human { it.copy(clock = Clock.at(9, 0)) }
        assertEquals("Cooperative · open 8:00 to 17:00", world.map.card?.title)
    }

    @Test
    fun aPlaceWithoutHoursShowsOnlyTheWalk() = runTest {
        val world = world()
        world.openMap()
        world.onAction(WorldAction.SelectMapPlace("Your farm"))
        // Round the wall at column 10: down to row 5, across and up to (12, 2) is 17 tiles, 3 minutes.
        assertEquals(PlaceCard("Your farm", "Your farm", walk = "3 min walk"), world.map.card)

        world.onAction(WorldAction.Moved(Tile(2, 2)))
        world.onAction(WorldAction.SelectMapPlace("Market"))
        world.onAction(WorldAction.Moved(Tile(2, 1)))
        assertEquals("1 min walk", world.map.card?.walk)

        world.onAction(WorldAction.SelectMapPlace(null))
        assertNull(world.map.card)
    }

    @Test
    fun youAreHereInsideAPlace() = runTest {
        val world = world()
        world.onAction(WorldAction.Moved(Tile(1, 3)))
        world.onAction(WorldAction.Moved(Tile(1, 4)))
        world.onAction(WorldAction.Moved(Tile(2, 4)))
        // Walk along row 4 to the plaza (7..8, 4).
        for (x in 3..7) world.onAction(WorldAction.Moved(Tile(x, 4)))
        world.openMap()
        world.onAction(WorldAction.SelectMapPlace("Plaza"))
        assertEquals("You're here", world.map.card?.walk)
    }

    @Test
    fun thePlazaCountsTheStallsOpenNow() = runTest {
        val world = world()
        world.openMap()
        world.onAction(WorldAction.SelectMapPlace("Plaza"))
        // 05:00: buyers come from 06:00 (the first buyer wave).
        assertEquals(
            PlaceCard(
                "Plaza",
                "Plaza",
                walk = "2 min walk",
                stalls = "Stalls closed now · buyers from 6:00",
                rent = "Stall rent ₱100 a night",
            ),
            world.map.card,
        )

        human { it.copy(clock = Clock.at(7, 0)) }
        assertEquals("No stalls open now", world.map.card?.stalls)

        val tomato =
            StallListing(
                ItemIds.TOMATO,
                listOf(Batch(quantity = 5, acquiredOn = GameDate(1))),
                Tier.FAIR,
                Clock.at(6, 0),
            )
        human { it.copy(stall = Stall(listOf(tomato))) }
        assertEquals("1 stall open now", world.map.card?.stalls)

        human { it.copy(clock = Clock.at(19, 0)) }
        assertEquals("Stalls closed now · buyers from 6:00 tomorrow", world.map.card?.stalls)
    }

    @Test
    fun fromARoomYouAreAtItsDoorOnTheVillage() = runTest {
        val world = world()
        // East along row 2 to the house door at (6, 2): into house-1, whose door leads back to the house-door spawn.
        for (x in 2..6) world.onAction(WorldAction.Moved(Tile(x, 2)))
        assertEquals("house-1", world.ui.map?.id)
        world.openMap()
        assertEquals(PixelPoint(88, 56), world.map.you, "the village's house-door spawn, tile (5, 3)")
    }
}
