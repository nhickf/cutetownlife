package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.data.GameRepository
import com.creativegrpcx.cutetownlife.core.model.Calendar
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.ContestKind
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.ContestPlace
import com.creativegrpcx.cutetownlife.core.sim.ContestResult
import com.creativegrpcx.cutetownlife.core.sim.Outcome
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Quality
import com.creativegrpcx.cutetownlife.core.sim.Storm
import com.creativegrpcx.cutetownlife.core.sim.StormStrength
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.contestEntryOf
import com.creativegrpcx.cutetownlife.core.sim.judgedScore
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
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

/** The festival day on screen (CTL-868, D-901, D-902): the plaza's dress, the noon notice, the contest sheet, the run. */
@OptIn(ExperimentalCoroutinesApi::class)
class FestivalViewModelTest {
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
    fun openTheSlot() = runTest { fake.open(1) }

    private fun TestScope.world(): WorldViewModel {
        val viewModel = WorldViewModel(slot = 1, game = game, resources = TestMaps)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
        return viewModel
    }

    private val WorldViewModel.ui get() = state.value
    private val player get() = fake.game.value!!.player
    private val engine get() = fake.game.value!!.state

    private fun human(change: (Player) -> Player) {
        fake.update { s -> s.copy(players = s.players.map { if (it.human) change(it) else it }) }
    }

    /** Today is [festival]'s day, [at] on the clock. */
    private suspend fun festivalDay(festival: String, at: Clock) {
        val day = Calendar.festivals.first { it.name == festival }.let { f ->
            (0 until 4 * GameDate.DAYS_PER_SEASON).map { GameDate(it + 1) }.first { Calendar.festivalOn(it) == f }
        }
        fake.update { it.copy(date = day) }
        fake.act(Action.Wait(at.minutes - player.clock.minutes))
        game.sent.clear()
    }

    private suspend fun WorldViewModel.byTheTable(): WorldViewModel {
        onAction(WorldAction.Moved(BY_THE_TABLE))
        return this
    }

    private fun TiledMap.festivalObjects() = sprites.filter { "festival" in it.properties }.map { it.name } +
        interactables.filter { "festival" in it.properties }.map { it.name }

    // ---- withFestival -------------------------------------------------------------------------------------------

    private suspend fun village(): TiledMap =
        TiledMap.parse("village-v1", TestMaps.read("files/maps/village-v1.tmj").decodeToString())

    @Test
    fun noFestivalOrBeforeNoonLeavesNoFestivalObjects() = runTest {
        val map = village()
        assertTrue(map.festivalObjects().isNotEmpty(), "the test village carries them")
        assertEquals(emptyList(), map.withFestival(null).festivalObjects())
        assertNull(festivalDress(GameDate(1), Clock.at(14, 0)), "a day without a festival")
        assertNull(festivalDress(GameDate(31), Clock.at(11, 59)), "the morning is a normal market")
    }

    @Test
    fun thePlantingFestivalHasItsBuntingAndTheTableOnThePlaza() = runTest {
        val dress = assertNotNull(festivalDress(GameDate(31), Clock.at(12, 0)))
        val map = village().withFestival(dress)
        assertEquals(listOf("Deco/Bunting planting"), map.sprites.filter { it.name == "Bunting" }.map { it.sprite })
        assertTrue(map.interactables.any { it.kind == "contest" })
        assertTrue(map.sprites.none { it.name == "Parol" })
    }

    @Test
    fun christmasAddsParolsAndTheBazaarIsIndoors() = runTest {
        val christmas = assertNotNull(festivalDress(GameDate(109), Clock.at(13, 0)))
        assertEquals("Deco/Bunting christmas", christmas.bunting)
        assertTrue(village().withFestival(christmas).sprites.any { it.name == "Parol" })

        val bazaar = assertNotNull(festivalDress(GameDate(46), Clock.at(13, 0)))
        assertEquals("Rainy Day Bazaar", bazaar.festival)
        assertTrue(village().withFestival(bazaar).interactables.none { it.kind == "contest" }, "no table on the plaza")
        val coop = TiledMap.parse(
            "cooperative",
            """{"width":6,"height":6,"tilewidth":16,"tileheight":16,"tilesets":[],"layers":[{"type":"objectgroup",
            "name":"objects","objects":[{"id":1,"name":"Contest table","x":0,"y":0,"width":16,"height":16,"properties":[
            {"name":"sprite","type":"string","value":"Prop/Contest table"},{"name":"use","type":"string","value":"contest"},
            {"name":"festival","type":"string","value":"table"},{"name":"at","type":"string","value":"indoor"}]}]}]}""",
        )
        assertEquals(1, coop.withFestival(bazaar).interactables.size)
        assertEquals(0, coop.withFestival(christmas).interactables.size)
        assertEquals(0, coop.withFestival(null).interactables.size)
    }

    @Test
    fun theHarvestFairsBuntingIsTheHarvestOne() {
        assertEquals("Deco/Bunting harvest", buntingOf("Harvest Fair"))
        assertEquals("Deco/Bunting harvest", buntingOf("Rice Harvest Thanksgiving"))
        assertEquals("Deco/Bunting", buntingOf("Village Fiesta"))
    }

    // ---- The plaza and the noon notice --------------------------------------------------------------------------

    @Test
    fun theVillageIsDressedOnlyOnAFestivalDayFromNoon() = runTest {
        val world = world()
        assertEquals(emptyList(), world.ui.map!!.festivalObjects(), "an ordinary day")

        festivalDay("Planting Festival", Clock.at(11, 0))
        assertEquals(emptyList(), world.ui.map!!.festivalObjects(), "the morning")

        fake.act(Action.Wait(60))
        val dressed = world.ui.map!!
        assertTrue(dressed.interactables.any { it.kind == "contest" })
        assertEquals("Deco/Bunting planting", dressed.sprites.first { it.name == "Bunting" }.sprite)
        assertEquals(Verb.Talk, world.byTheTable().ui.inReach?.verb)

        // The next morning it is a plain plaza again.
        fake.update { it.copy(date = GameDate(32)) }
        fake.act(Action.Wait(1))
        assertTrue(world.ui.map!!.festivalObjects().isEmpty() || Calendar.festivalOn(engine.date) != null)
    }

    @Test
    fun theNoonToastComesOncePerDay() = runTest {
        val world = world()
        festivalDay("Planting Festival", Clock.at(11, 30))
        assertNull(world.ui.toast)
        fake.act(Action.Wait(60))
        assertEquals("The festival has started at the plaza.", world.ui.toast?.message)
        world.onAction(WorldAction.ToastShown)
        fake.act(Action.Wait(30))
        assertNull(world.ui.toast, "not again the same day")
    }

    @Test
    fun theBazaarsToastNamesTheCooperative() = runTest {
        val world = world()
        festivalDay("Rainy Day Bazaar", Clock.at(11, 30))
        fake.act(Action.Wait(60))
        assertEquals("The festival has started at the cooperative.", world.ui.toast?.message)
    }

    @Test
    fun aTyphoonCancelsTheContestAndSaysSo() = runTest {
        val world = world()
        festivalDay("Planting Festival", Clock.at(11, 30))
        fake.update { it.copy(stormToday = Storm(StormStrength.TYPHOON, it.date, it.date, 40)) }
        fake.act(Action.Wait(60))
        assertEquals("The contest is cancelled for the typhoon.", world.ui.toast?.message)

        world.byTheTable().onAction(WorldAction.Use)
        val sheet = assertNotNull(world.ui.contest)
        assertEquals("Cancelled for the typhoon.", sheet.status)
        assertFalse(sheet.canAct)
    }

    // ---- The sheets ---------------------------------------------------------------------------------------------

    @Test
    fun theJudgedSheetPreselectsTheBestAndThePreviewIsTheEngines() = runTest {
        val world = world()
        festivalDay("Summer Fruit Fair", Clock.at(12, 30))
        human {
            it.copy(
                inventory = it.inventory.add(ItemIds.TOMATO, 3, engine.date)
                    .add(ItemIds.TOMATO, 1, engine.date, Quality.GOLD)
                    .add(ItemIds.PUMPKIN, 2, GameDate(engine.date.day - 3), Quality.SILVER)
                    .add(ItemIds.RICE, 5, engine.date),
            )
        }
        world.byTheTable().onAction(WorldAction.Use)
        val sheet = assertNotNull(world.ui.contest)
        assertEquals("Best fruit", sheet.title)
        assertEquals("Summer Fruit Fair · run by Rudy", sheet.subtitle)
        assertEquals("Prizes ₱800 · ₱400 · ₱200", sheet.prizes)
        assertEquals("Entries close at 18:00", sheet.closes)
        assertEquals(
            "Quality first, then freshness: Gold 60, Silver 40, Normal 20, up to 16 for freshness, 10 for care",
            sheet.rule,
        )
        assertEquals(3, sheet.rows.size, "tomato normal and gold, pumpkin silver; no rice")
        for (row in sheet.rows) {
            assertEquals(engine.judgedScore(player.id, row.itemId, row.quality), row.score)
        }
        val best = assertNotNull(sheet.choice)
        assertEquals(ItemIds.TOMATO to Quality.GOLD, best.itemId to best.quality)
        assertEquals(86, best.score, "gold 60 + fresh 16 + care 10")

        // Another row is a WorldAction; Enter sends the picked one.
        world.onAction(WorldAction.SelectContestRow(ItemIds.PUMPKIN, Quality.SILVER))
        assertEquals(ItemIds.PUMPKIN, world.ui.contest?.choice?.itemId)
        world.onAction(WorldAction.EnterJudged)
        assertEquals(Action.EnterContest(itemId = ItemIds.PUMPKIN, quality = Quality.SILVER), game.sent.last())
        val entered = assertNotNull(world.ui.contest)
        assertEquals("You're entered. Results tonight.", entered.entered)
        assertEquals(engine.contestEntryOf(player.id)?.score, entered.enteredScore)
        assertFalse(entered.canAct)
        assertEquals("Entered: score ${entered.enteredScore}.", world.ui.toast?.message)
    }

    @Test
    fun anEmptyBagSaysSo() = runTest {
        val world = world()
        festivalDay("Summer Fruit Fair", Clock.at(12, 30))
        world.byTheTable().onAction(WorldAction.Use)
        val sheet = assertNotNull(world.ui.contest)
        assertEquals("Nothing in your bag for this contest.", sheet.emptyLine)
        assertTrue(sheet.rows.isEmpty())
    }

    @Test
    fun thePlayedSheetHasACostAutoAndPlay() = runTest {
        val world = world()
        festivalDay("Planting Festival", Clock.at(12, 30))
        world.byTheTable().onAction(WorldAction.Use)
        val sheet = assertNotNull(world.ui.contest)
        assertEquals(ContestKind.PLAYED, sheet.kind)
        assertEquals("Rice-planting race", sheet.title)
        assertEquals("Planting Festival · run by Grandma Pilar", sheet.subtitle)
        assertEquals("Tap when the marker is over the zone. Ten beats.", sheet.rule)
        assertEquals("60 min · 10 stamina", sheet.cost)
        assertEquals("Auto (score 60)", sheet.autoLabel)
        assertTrue(sheet.canAct)

        world.onAction(WorldAction.AutoContest)
        assertEquals(Action.EnterContest(score = null), game.sent.last())
        assertEquals(60, engine.contestEntryOf(player.id)?.score)
        assertEquals("You're entered. Results tonight.", world.ui.contest?.entered)
    }

    @Test
    fun playingRunsTheBarThenEntersTheScore() = runTest {
        val world = world()
        festivalDay("Planting Festival", Clock.at(12, 30))
        world.byTheTable().onAction(WorldAction.Use)
        world.onAction(WorldAction.PlayContest)
        val play = assertNotNull(world.ui.contest?.play)
        assertTrue(play.rested, "a full day's stamina is above half")
        assertTrue(world.ui.holdsWalking, "walking waits while the game runs")
        assertNull(play.runScore)

        // Back closes the game first, the sheet after it.
        world.onAction(WorldAction.Back)
        assertNull(world.ui.contest?.play)
        assertNotNull(world.ui.contest)
        assertFalse(world.ui.holdsWalking)
        world.onAction(WorldAction.Back)
        assertNull(world.ui.contest)

        world.onAction(WorldAction.Use)
        world.onAction(WorldAction.PlayContest)
        world.onAction(WorldAction.ContestRunDone(84))
        assertEquals(84, world.ui.contest?.play?.runScore)
        assertEquals(60, world.ui.contest?.play?.autoScore)
        world.onAction(WorldAction.EnterRunScore)
        assertEquals(Action.EnterContest(score = 84), game.sent.last())
        assertEquals(84, engine.contestEntryOf(player.id)?.score)
        assertNull(world.ui.contest?.play)
    }

    @Test
    fun aTiredPlayerCantPlayAndTheEngineSaysWhy() = runTest {
        val world = world()
        festivalDay("Planting Festival", Clock.at(12, 30))
        human { it.copy(stamina = 4) }
        world.byTheTable().onAction(WorldAction.Use)
        val sheet = assertNotNull(world.ui.contest)
        assertEquals("Too tired: 10 stamina needed.", sheet.status)
        assertFalse(sheet.canAct)
    }

    @Test
    fun theTableOutsideTheHoursSaysWhenEntriesAreOpen() = runTest {
        val world = world()
        festivalDay("Planting Festival", Clock.at(18, 30))
        world.byTheTable().onAction(WorldAction.Use)
        assertEquals("Entries are open 12:00 to 18:00.", world.ui.contest?.status)
    }

    @Test
    fun aTapBesideTheTableOpensItToo() = runTest {
        val world = world()
        festivalDay("Planting Festival", Clock.at(12, 30))
        world.onAction(WorldAction.Moved(BY_THE_TABLE))
        world.onAction(WorldAction.UseAt(Tile(19, 0)))
        assertNotNull(world.ui.contest)
    }

    // ---- The mini-game, pure ------------------------------------------------------------------------------------

    @Test
    fun beatsAreGradedByTheirDistanceFromTheCentre() {
        assertEquals(Beat.Perfect, beatAt(0f))
        assertEquals(Beat.Perfect, beatAt(-3f))
        assertEquals(Beat.Perfect, beatAt(3f))
        assertEquals(Beat.Good, beatAt(3.01f))
        assertEquals(Beat.Good, beatAt(-12f))
        assertEquals(Beat.Miss, beatAt(12.5f))
        assertEquals(Beat.Miss, beatAt(-60f))
    }

    @Test
    fun aRunsScoreAddsTheBeatsAndTheRestedBonus() {
        assertEquals(104, contestRunScore(List(10) { Beat.Perfect }, rested = true))
        assertEquals(100, contestRunScore(List(10) { Beat.Perfect }, rested = false))
        val mixed = List(4) { Beat.Perfect } + List(3) { Beat.Good } + List(3) { Beat.Miss }
        assertEquals(40 + 18, contestRunScore(mixed, rested = false))
        assertEquals(40 + 18 + 4, contestRunScore(mixed, rested = true))
        assertEquals(0, contestRunScore(List(10) { Beat.Miss }, rested = false))
        assertEquals(engine.tunables.contest.maxPlayedScore, 104)
    }

    @Test
    fun theMarkerSpeedsUpOnThreePerfectsAndAMissSlowsItBack() {
        assertEquals(1f, nextSpeed(1f, listOf(Beat.Perfect, Beat.Perfect)))
        assertEquals(1.15f, nextSpeed(1f, List(3) { Beat.Perfect }), 0.0001f)
        assertEquals(1.15f * 1.15f, nextSpeed(1.15f, List(4) { Beat.Perfect }), 0.0001f)
        assertEquals(1.6f, nextSpeed(1.55f, List(6) { Beat.Perfect }), 0.0001f, "at most 1.6")
        assertEquals(1.15f, nextSpeed(1.15f, listOf(Beat.Perfect, Beat.Perfect, Beat.Perfect, Beat.Good)))
        assertEquals(1f, nextSpeed(1.4f, List(3) { Beat.Perfect } + Beat.Miss))
    }

    @Test
    fun theRunStateGradesTapsAndTurnsAtTheEnds() {
        val run = ContestRunState(rested = true)
        run.advance(0.5f)
        assertTrue(run.marker > -CONTEST_BAR_PX / 2f)
        repeat(10) { run.beat() }
        assertTrue(run.done)
        assertNull(run.beat(), "ten beats and no more")
        assertEquals(contestRunScore(run.beats.toList(), true), run.score())
        val sweep = ContestRunState(rested = false)
        repeat(300) { sweep.advance(0.05f) }
        assertTrue(sweep.marker in -CONTEST_BAR_PX / 2f..CONTEST_BAR_PX / 2f)
    }

    // ---- The results card ---------------------------------------------------------------------------------------

    @Test
    fun theResultsCardShowsAfterTheNightAndIsDismissed() = runTest {
        val world = world()
        festivalDay("Planting Festival", Clock.at(12, 30))
        world.byTheTable().onAction(WorldAction.Use)
        world.onAction(WorldAction.AutoContest)
        game.act(Action.Sleep)
        assertNotNull(world.ui.night)
        val card = assertNotNull(world.ui.contestResults)
        assertEquals("Rice-planting race", card.contest)
        assertEquals("Planting Festival", card.festival)
        assertTrue(card.you.startsWith("You placed") || card.you.startsWith("You came"), card.you)
        assertEquals(3, card.top.size)

        world.onAction(WorldAction.DismissNight)
        assertNotNull(world.ui.contestResults, "after the summary")
        world.onAction(WorldAction.Moved(Tile(1, 3)))
        assertNull(world.ui.contestResults)
        assertNotNull(world.ui.morning, "the morning card waits for the next step")
    }

    @Test
    fun noEntryNoCard() = runTest {
        val world = world()
        festivalDay("Planting Festival", Clock.at(12, 30))
        game.act(Action.Sleep)
        assertNull(world.ui.contestResults)
    }

    @Test
    fun theResultsCardNamesYourPlacePrizeAndReputation() {
        val result = ContestResult(
            festival = "Planting Festival",
            contest = "Rice-planting race",
            organiser = "pilar",
            ranking = listOf(
                ContestPlace("a", "Ana", 90, 1, 800, 3),
                ContestPlace("p1", "Juan", 78, 2, 400, 2),
                ContestPlace("b", "Ben", 70, 3, 200, 1),
                ContestPlace("c", "Cora", 61, 4),
            ),
        )
        val card = assertNotNull(contestResultsCard(result, "p1"))
        assertEquals("You placed 2nd · 78", card.you)
        assertEquals("Prize ₱400 from the Village Fund", card.prize)
        assertEquals("+2 reputation", card.reputation)
        assertEquals(listOf("Icon/Ribbon first", "Icon/Ribbon second", "Icon/Ribbon third"), card.top.map { it.ribbon })
        assertEquals(listOf(true), card.top.filter { it.you }.map { true })

        val fourth = assertNotNull(contestResultsCard(result, "c"))
        assertEquals("You came 4th · 61", fourth.you)
        assertNull(fourth.prize)
        assertNull(fourth.reputation)
        assertNull(contestResultsCard(result, "nobody"))
        assertEquals("11th", ordinal(11))
        assertEquals("22nd", ordinal(22))
    }

    @Test
    fun theFiestaDoublesThePrizesLine() = runTest {
        val world = world()
        festivalDay("Village Fiesta", Clock.at(12, 30))
        world.byTheTable().onAction(WorldAction.Use)
        assertEquals("Prizes ₱1,600 · ₱800 · ₱400", world.ui.contest?.prizes)
    }

    private companion object {
        val BY_THE_TABLE = Tile(18, 1)
    }
}
