package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.ProjectRun
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.TownProject
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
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

/** The Map app's Region view (CTL-1000, D-1501): open, closed and later places' cards, who is where, the tabs. */
@OptIn(ExperimentalCoroutinesApi::class)
class PhoneRegionTest {
    @BeforeTest
    fun mainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun reset() = Dispatchers.resetMain()

    private fun world(vararg built: TownProject): GameState =
        GameState.newSolo(seed = 1, role = Role.FARMER).copy(projects = built.toSet())

    private fun GameState.region(
        selected: RegionPlace?,
        at: RegionPlace = RegionPlace.VILLAGE,
        elsewhere: Map<String, String> = emptyMap(),
    ) = regionMap(players.first { it.human }, at, selected, elsewhere)

    @Test
    fun aNewVillageHasEveryPlaceClosedButItself() {
        val map = world().region(null)
        assertEquals(RegionPlace.entries, map.places.map { it.place })
        assertEquals(listOf(true, false, false, false, false), map.places.map { it.open })
        assertEquals("Village · You are here", map.places.first().label)
        assertEquals("Coast · Opens with the fishing pier", map.places[1].label)
        assertEquals("City · Opens with the waiting shed and the road repair", map.places[3].label)
        assertEquals("Island · A later update", map.places[4].label)
        assertEquals("Tap a place for the way there.", map.hint)
        assertNull(map.card)
        assertTrue(map.who.isEmpty())
    }

    @Test
    fun anOpenQuarrySaysTheWayThere() {
        val card = world(TownProject.QUARRY_ROAD).region(RegionPlace.QUARRY).card!!
        assertEquals("Quarry · 40 min by jeep · ₱25", card.title)
        assertEquals(listOf("Jeeps 06:00–18:00 from the jeep stop", "Travel from the jeep stop"), card.lines)
        assertNull(card.progress)
    }

    @Test
    fun theOpenCoastAndCityHaveNoMapYet() {
        val state = world(TownProject.FISHING_PIER, TownProject.WAITING_SHED, TownProject.QUARRY_ROAD)
        val coast = state.region(RegionPlace.COAST).card!!
        assertEquals("Coast · 30 min by jeep · ₱20", coast.title)
        assertEquals(listOf("Jeeps 06:00–18:00 from the jeep stop", "Its map comes in a later update."), coast.lines)
        val city = state.region(RegionPlace.CITY).card!!
        assertEquals("City · 60 min by jeep · ₱30 each way", city.title)
        assertEquals("Jeeps 06:00–18:00 from the waiting shed", city.lines.first())
    }

    @Test
    fun aClosedPlaceShowsItsProjectsProgress() {
        val state = world().copy(
            townProject = ProjectRun(TownProject.FISHING_PIER, funded = 22_400, startedOn = 1),
        )
        val card = state.region(RegionPlace.COAST).card!!
        assertEquals("Coast · opens with the fishing pier", card.title)
        assertEquals(
            listOf("Fishing pier: ₱22,400 of ₱40,000", "The council picks projects; the Fund pays for them."),
            card.lines,
        )
        assertEquals(0.56f, card.progress)

        val notStarted = world(TownProject.QUARRY_ROAD).region(RegionPlace.CITY).card!!
        assertEquals("City · opens with the waiting shed", notStarted.title)
        assertEquals("Waiting shed: not started", notStarted.lines.first())
        assertNull(notStarted.progress)
    }

    @Test
    fun aProjectBuildingSaysWhenItIsDone() {
        val state = world().copy(
            townProject = ProjectRun(
                TownProject.QUARRY_ROAD,
                funded = 15_000,
                startedOn = 1,
                buildingFrom = 2,
                doneOn = 8,
            ),
        )
        val card = state.region(RegionPlace.QUARRY).card!!
        assertEquals("Road repair: building · done Dry 8", card.lines.first())
        assertEquals(1f, card.progress)
    }

    @Test
    fun theIslandIsALaterUpdate() {
        val card = world(*TownProject.entries.toTypedArray()).region(RegionPlace.ISLAND).card!!
        assertEquals("Island · 45 min by boat · ₱50", card.title)
        assertEquals(listOf("A later update"), card.lines)
        assertFalse(world(*TownProject.entries.toTypedArray()).region(null).places.last().open)
    }

    @Test
    fun youAreHereFollowsYouToTheQuarry() {
        assertEquals(RegionPlace.QUARRY, regionOf(QUARRY_MAP))
        assertEquals(RegionPlace.QUARRY, regionOf(CAVE))
        assertEquals(RegionPlace.VILLAGE, regionOf("house-1"))
        assertEquals(RegionPlace.VILLAGE, regionOf(null))
        val map = world(TownProject.QUARRY_ROAD).region(RegionPlace.QUARRY, at = RegionPlace.QUARRY)
        assertEquals(RegionPlace.QUARRY, map.you)
        assertEquals("Quarry · You are here", map.places[2].label)
        assertEquals("Village", map.places[0].label)
        assertEquals("You are here", map.card!!.lines.last())
    }

    @Test
    fun onAServerEachPlaceListsWhoIsThere() {
        val state = world(TownProject.QUARRY_ROAD)
        val me = state.players.first { it.human }
        val others = state.players.filter { !it.human }.take(2)
        val spots = mapOf(me.id to QUARRY_MAP, others[0].id to QUARRY_MAP, others[1].id to "house-2")
        val map = state.region(RegionPlace.QUARRY, elsewhere = spots)
        val a = others[0].name
        val b = others[1].name
        assertEquals(listOf("$a is at the Quarry"), map.card!!.who)
        assertEquals(
            listOf("$a is at the Quarry", "$b is in the Village").sorted(),
            map.who.sorted(),
            "a player in a room counts as the village; you aren't listed",
        )
    }

    private fun TestScope.vm(game: FakeGameRepository): WorldViewModel {
        val viewModel = WorldViewModel(slot = 1, game = game, resources = TestMaps)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
        return viewModel
    }

    @Test
    fun theTabsSwitchAndTheVillageStaysTheDefault() = runTest {
        val world = vm(FakeGameRepository())
        world.onAction(WorldAction.OpenPhone)
        world.onAction(WorldAction.OpenPhoneApp(PhoneApp.Map))
        val map = { (world.state.value.phone as PhoneSheet.MapApp).map }
        assertEquals(MapTab.Village, map().tab)
        assertNull(map().region)

        world.onAction(WorldAction.SelectMapTab(MapTab.Region))
        assertEquals(MapTab.Region, map().tab)
        assertEquals(RegionPlace.VILLAGE, map().region?.you)
        world.onAction(WorldAction.SelectRegionPlace(RegionPlace.QUARRY))
        assertEquals("Quarry · opens with the road repair", map().region?.card?.title)

        world.onAction(WorldAction.SelectMapTab(MapTab.Village))
        assertNull(map().region)
        world.onAction(WorldAction.SelectMapTab(MapTab.Region))
        assertEquals(RegionPlace.QUARRY, map().region?.selected, "the selection stays while the app is open")
    }
}
