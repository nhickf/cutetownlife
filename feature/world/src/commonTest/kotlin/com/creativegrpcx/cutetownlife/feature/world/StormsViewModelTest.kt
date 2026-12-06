package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Animal
import com.creativegrpcx.cutetownlife.core.sim.AnimalKind
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Plot
import com.creativegrpcx.cutetownlife.core.sim.Storm
import com.creativegrpcx.cutetownlife.core.sim.StormStrength
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.insurancePayout
import com.creativegrpcx.cutetownlife.core.sim.seasonStart
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
import com.creativegrpcx.cutetownlife.core.ui.pesos
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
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

/** Storms on screen (CTL-813, D-206): the landfall card, the HUD's storm icon, the warning's advice, the FX. */
@OptIn(ExperimentalCoroutinesApi::class)
class StormsViewModelTest {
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

    private fun human(change: (Player) -> Player) = game.update { s ->
        s.copy(players = s.players.map { if (it.human) change(it) else it })
    }

    /** A [strength] storm landing [inDays] mornings from now, announced today; no other storm is rolled. */
    private fun stormIn(strength: StormStrength, lossPercent: Int = 40, inDays: Int = 1) = game.update { s ->
        s.copy(
            storms = listOf(Storm(strength, GameDate(s.date.day + inDays), s.date, lossPercent)),
            tunables = s.tunables.copy(stormTenthsPerSeason = emptyMap()),
        )
    }

    private fun growing(cropId: String) = Plot.Growing(
        cropId = cropId,
        daysGrown = 2,
        wateredToday = false,
        daysNeeded = 10,
        yieldUnits = 20,
        regrowsLeft = 0,
    )

    private val hen = Animal(id = 1, kind = AnimalKind.CHICKEN, fedDays = 7)

    @Test
    fun aTyphoonWithCropsAndHens() = runTest {
        val world = world()
        human {
            it.copy(
                plots = listOf(growing(ItemIds.TOMATO), growing(ItemIds.TOMATO), growing(ItemIds.CABBAGE), Plot.Empty),
                animals = listOf(hen),
            )
        }
        stormIn(StormStrength.TYPHOON, lossPercent = 40)
        game.act(Action.Sleep)

        val card = assertNotNull(world.ui.landfall)
        assertEquals("The typhoon is here", card.title)
        assertEquals(listOf("Tomato · 2 plots · yield −40%", "Cabbage · 1 plot · yield −40%"), card.field)
        // A typhoon takes no happiness (the engine's stormHappiness is 0): only the eggs.
        assertEquals(listOf("Hens won't lay tonight"), card.animals)
        assertEquals("The wholesale market has 30% fewer vegetables today", card.village)
        assertEquals(WeatherIcon.Storm, world.ui.hud?.weather)
        assertEquals(WeatherIcon.Storm, world.ui.morning?.weather)
    }

    @Test
    fun anInsuredFieldShowsTonightsPayout() = runTest {
        // CTL-843: an insured player's card adds what crop insurance pays tonight for the kg the storm took.
        val world = world()
        val covered = seasonStart(game.game.value!!.state.date.next())
        human {
            it.copy(plots = listOf(growing(ItemIds.TOMATO), growing(ItemIds.TOMATO)), insuredSeason = covered)
        }
        stormIn(StormStrength.TYPHOON, lossPercent = 40)
        game.act(Action.Sleep)

        val card = assertNotNull(world.ui.landfall)
        val morning = game.game.value!!.state
        val player = morning.players.single { it.human }
        assertEquals(mapOf(ItemIds.TOMATO to 16L), player.insuranceClaim) // 2 × (20 − 12)
        val payout = morning.insurancePayout(player)
        assertTrue(payout > 0)
        assertEquals(listOf("Tomato · 2 plots · yield −40%", "Insurance pays ${pesos(payout)} tonight"), card.field)
    }

    @Test
    fun aStormOnAnEmptyFieldWithoutAnimals() = runTest {
        val world = world()
        human { it.copy(plots = it.plots.map { Plot.Empty }, animals = emptyList()) }
        stormIn(StormStrength.STORM, lossPercent = 12)
        game.act(Action.Sleep)

        val card = assertNotNull(world.ui.landfall)
        assertEquals("The storm is here", card.title)
        assertEquals(listOf("Nothing was in the field"), card.field)
        assertEquals(emptyList(), card.animals, "nothing for players without animals")
        assertEquals("Fewer shoppers today", card.village)
        assertEquals(WeatherIcon.Storm, world.ui.hud?.weather, "a storm of any strength")
    }

    @Test
    fun aStormMakesAnimalsUnhappyButHensStillLay() = runTest {
        val world = world()
        human { it.copy(animals = listOf(hen)) }
        stormIn(StormStrength.STORM, lossPercent = 10)
        game.act(Action.Sleep)
        assertEquals(listOf("Your animals are unhappy"), world.ui.landfall?.animals)
    }

    @Test
    fun aSuperTyphoonWithHensAndCrops() = runTest {
        val world = world()
        human {
            it.copy(plots = listOf(growing(ItemIds.TOMATO), Plot.Empty, Plot.Empty, Plot.Empty), animals = listOf(hen))
        }
        stormIn(StormStrength.SUPER_TYPHOON, lossPercent = 70)
        game.act(Action.Sleep)

        val card = assertNotNull(world.ui.landfall)
        assertEquals("The super typhoon is here", card.title)
        assertEquals(listOf("Tomato · 1 plot · yield −70%"), card.field)
        assertEquals(listOf("Hens won't lay tonight", "Your animals are unhappy"), card.animals)
        assertEquals("The market and the stalls are closed today", card.village)
    }

    @Test
    fun theCardShowsOnceBeforeTheMorningCard() = runTest {
        val world = world()
        stormIn(StormStrength.TYPHOON)
        game.act(Action.Sleep)
        assertNotNull(world.ui.night)
        assertNotNull(world.ui.landfall)

        world.onAction(WorldAction.DismissNight)
        // The first step puts the landfall card away; the morning card is still there for the next.
        world.onAction(WorldAction.Moved(Tile(1, 3)))
        assertNull(world.ui.landfall)
        assertNotNull(world.ui.morning)
        world.onAction(WorldAction.Moved(Tile(1, 4)))
        assertNull(world.ui.morning)

        // Later states of the same day don't bring it back, nor does a calm night.
        game.act(Action.Wait(30))
        assertNull(world.ui.landfall)
        game.act(Action.Sleep)
        assertNull(world.ui.landfall)
        assertTrue(world.ui.hud?.weather != WeatherIcon.Storm)
    }

    @Test
    fun okPutsTheCardAway() = runTest {
        val world = world()
        stormIn(StormStrength.STORM)
        game.act(Action.Sleep)
        world.onAction(WorldAction.DismissNight)
        world.onAction(WorldAction.DismissLandfall)
        assertNull(world.ui.landfall)
        assertNotNull(world.ui.morning)
    }

    @Test
    fun theWarningCarriesTheAdviceWithTheEnginesNumbers() = runTest {
        val world = world()
        stormIn(StormStrength.TYPHOON, inDays = 3)
        game.act(Action.Sleep)
        val sheet = assertNotNull(world.ui.night)
        assertTrue(sheet.storms.isNotEmpty())
        assertEquals("Harvest ripe crops, or pick early (half grown or more) for 60% of the yield.", sheet.stormAdvice)
        assertNull(world.ui.landfall, "no landfall yet")

        // The advice follows the Tunables.
        game.update { s ->
            s.copy(tunables = s.tunables.copy(earlyHarvestMinGrowthPercent = 40, earlyHarvestYieldPercent = 55))
        }
        game.act(Action.Sleep)
        assertEquals(
            "Harvest ripe crops, or pick early (40% grown or more) for 55% of the yield.",
            world.ui.night?.stormAdvice,
        )
    }

    @Test
    fun aSuperTyphoonWarningAdvisesTheLowerFloor() = runTest {
        // CTL-837: before a super typhoon the engine lets a quarter-grown crop be picked early.
        val world = world()
        stormIn(StormStrength.SUPER_TYPHOON, lossPercent = 70, inDays = 3)
        game.act(Action.Sleep)
        assertEquals(
            "Harvest ripe crops, or pick early (25% grown or more) for 60% of the yield.",
            world.ui.night?.stormAdvice,
        )
    }

    @Test
    fun aCalmNightHasNoAdvice() = runTest {
        val world = world()
        game.update { s -> s.copy(storms = emptyList(), tunables = s.tunables.copy(stormTenthsPerSeason = emptyMap())) }
        game.act(Action.Sleep)
        assertNull(world.ui.night?.stormAdvice)
    }

    @Test
    fun theFxFollowTheDayAndStayOutdoors() = runTest {
        val world = world()
        stormIn(StormStrength.TYPHOON)
        game.act(Action.Sleep)
        world.onAction(WorldAction.DismissNight)
        // The night wakes you at home: no weather indoors.
        assertEquals("house-1", world.ui.map?.id)
        assertNull(world.ui.fx)
        // Out of the door into the village.
        world.onAction(WorldAction.Moved(Tile(3, 6)))
        assertEquals("village-v1", world.ui.map?.id)
        val fx = assertNotNull(world.ui.fx)
        assertEquals(listOf(FxLayer.RainHeavy, FxLayer.Wind), fx.layers)
        assertTrue(fx.tinted)
        assertTrue(fx.scattered)
    }
}
