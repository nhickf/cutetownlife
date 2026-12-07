package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.data.TutorialProgress
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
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

/** The phone's Village Guide (CTL-857, D-106): Grandma Pilar's tips a play day at a time. */
@OptIn(ExperimentalCoroutinesApi::class)
class PhoneGuideViewModelTest {
    @BeforeTest
    fun mainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun reset() = Dispatchers.resetMain()

    private var game = FakeGameRepository(openTutorial = TutorialProgress())

    private fun TestScope.world(): WorldViewModel {
        val viewModel = WorldViewModel(slot = 1, game = game, resources = TestMaps)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
        return viewModel
    }

    private val WorldViewModel.ui get() = state.value

    private val WorldViewModel.guide get() = (ui.phone as PhoneSheet.GuideApp).guide

    private val WorldViewModel.guideTile get() = (ui.phone as PhoneSheet.Home).home.tiles
        .first { it.app == PhoneApp.VillageGuide }

    /** The human's play day [day] (they joined on day 1). */
    private fun onPlayDay(day: Int) = game.update { it.copy(date = GameDate(day)) }

    private fun WorldViewModel.openGuide() {
        onAction(WorldAction.OpenPhone)
        onAction(WorldAction.OpenPhoneApp(PhoneApp.VillageGuide))
    }

    @Test
    fun onDayOneOnlyTheFirstDayIsNewAndTheRestAreLocked() = runTest {
        val world = world()
        world.onAction(WorldAction.OpenPhone)
        val tile = world.guideTile
        assertEquals("NEW", tile.badge)
        assertEquals(false, tile.muted, "the tile is no longer muted")

        world.onAction(WorldAction.OpenPhoneApp(PhoneApp.VillageGuide))
        assertNull(world.ui.toast, "the guide opens: no 'Coming soon'")
        assertEquals(
            listOf(
                GuideRow(1, "Day 1 · Getting around", GuideStatus.New),
                GuideRow(2, "Day 2", GuideStatus.Locked),
                GuideRow(3, "Day 3", GuideStatus.Locked),
                GuideRow(4, "Day 4", GuideStatus.Locked),
                GuideRow(5, "Day 5", GuideStatus.Locked),
            ),
            world.guide.rows,
        )
        assertNull(world.guide.open)

        // A locked day doesn't open, and isn't marked read.
        world.onAction(WorldAction.OpenGuideDay(4))
        assertNull(world.guide.open)
        assertTrue(game.game.value!!.tutorial.guideRead.isEmpty())
    }

    @Test
    fun onDayFiveEveryDayIsReached() = runTest {
        onPlayDay(1)
        val world = world()
        onPlayDay(5)
        world.openGuide()
        assertEquals(
            listOf(
                "Day 1 · Getting around",
                "Day 2 · Your stall",
                "Day 3 · The market",
                "Day 4 · Storms",
                "Day 5 · The village",
            ),
            world.guide.rows.map { it.title },
        )
        assertTrue(world.guide.rows.all { it.status == GuideStatus.New })
    }

    @Test
    fun aSkippedTutorialStillFillsTheGuideAndADayShowsItsTipsAgain() = runTest {
        game = FakeGameRepository(openTutorial = TutorialProgress(skipped = true))
        val world = world()
        onPlayDay(3)
        world.openGuide()
        assertEquals(
            listOf(GuideStatus.New, GuideStatus.New, GuideStatus.New, GuideStatus.Locked, GuideStatus.Locked),
            world.guide.rows.map { it.status },
        )

        world.onAction(WorldAction.OpenGuideDay(2))
        val day = assertNotNull(world.guide.open)
        assertEquals(2, day.day)
        assertEquals("Day 2 · Your stall", day.title)
        // The day's tips in order, the same lines the tip panel shows.
        val running = game.game.value!!
        val expected = listOf(TutorialStep.SPOILAGE, TutorialStep.STALL)
            .map { tipLines(it, running.player, running.villageName, running.state.tunables.goals) }
        assertEquals(expected, day.tips)
        assertTrue(day.tips[0][0].startsWith("Fresh goods don't keep forever."))
        assertEquals(setOf(2), running.tutorial.guideRead)
        assertTrue(running.tutorial.skipped, "reading the guide doesn't bring the tips back")
    }

    @Test
    fun readMarksStayAndTheBadgeGoesOnceEveryReachedDayIsRead() = runTest {
        val world = world()
        onPlayDay(2)
        world.openGuide()
        world.onAction(WorldAction.OpenGuideDay(1))
        world.onAction(WorldAction.OpenGuideDay(null))
        assertEquals(
            listOf(GuideStatus.Read, GuideStatus.New),
            world.guide.rows.take(2).map { it.status },
        )
        world.onAction(WorldAction.PhoneBackToHome)
        assertEquals("NEW", world.guideTile.badge, "day 2 is still unread")

        world.onAction(WorldAction.OpenPhoneApp(PhoneApp.VillageGuide))
        world.onAction(WorldAction.OpenGuideDay(2))
        world.onAction(WorldAction.PhoneBackToHome)
        assertNull(world.guideTile.badge)
        assertEquals(setOf(1, 2), game.game.value!!.tutorial.guideRead)

        // A new play day reached brings the badge back.
        onPlayDay(3)
        assertEquals("NEW", world.guideTile.badge)
    }

    @Test
    fun backGoesToTheListFirstThenHome() = runTest {
        val world = world()
        world.openGuide()
        world.onAction(WorldAction.OpenGuideDay(1))
        assertNotNull(world.guide.open)

        world.onAction(WorldAction.Back)
        assertTrue(world.ui.phone is PhoneSheet.GuideApp)
        assertNull(world.guide.open)

        world.onAction(WorldAction.Back)
        assertTrue(world.ui.phone is PhoneSheet.Home)
    }
}
