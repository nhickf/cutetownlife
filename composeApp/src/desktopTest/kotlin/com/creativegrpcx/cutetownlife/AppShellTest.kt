package com.creativegrpcx.cutetownlife

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import com.creativegrpcx.cutetownlife.core.data.GameRepository
import com.creativegrpcx.cutetownlife.core.data.dataModule
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import com.creativegrpcx.cutetownlife.core.designsystem.PixelScale
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.render.CollisionGrid
import com.creativegrpcx.cutetownlife.core.render.Interactable
import com.creativegrpcx.cutetownlife.core.render.PixelPoint
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import com.creativegrpcx.cutetownlife.core.saves.PhotoStore
import com.creativegrpcx.cutetownlife.core.saves.SaveStore
import com.creativegrpcx.cutetownlife.core.saves.SettingsStore
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Haggle
import com.creativegrpcx.cutetownlife.core.sim.HeldTool
import com.creativegrpcx.cutetownlife.core.sim.Inventory
import com.creativegrpcx.cutetownlife.core.sim.PlayerAction
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Tier
import com.creativegrpcx.cutetownlife.core.sim.Tool
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import com.creativegrpcx.cutetownlife.core.sim.reduce
import com.creativegrpcx.cutetownlife.feature.play.playModule
import com.creativegrpcx.cutetownlife.feature.settings.settingsModule
import com.creativegrpcx.cutetownlife.feature.setup.ContinueGame
import com.creativegrpcx.cutetownlife.feature.setup.CreateScreen
import com.creativegrpcx.cutetownlife.feature.setup.CreateUiState
import com.creativegrpcx.cutetownlife.feature.setup.LookRow
import com.creativegrpcx.cutetownlife.feature.setup.SavesScreen
import com.creativegrpcx.cutetownlife.feature.setup.SavesUiState
import com.creativegrpcx.cutetownlife.feature.setup.SlotUi
import com.creativegrpcx.cutetownlife.feature.setup.TitleScreen
import com.creativegrpcx.cutetownlife.feature.setup.TitleUiState
import com.creativegrpcx.cutetownlife.feature.setup.setupModule
import com.creativegrpcx.cutetownlife.feature.world.Arrival
import com.creativegrpcx.cutetownlife.feature.world.Blocked
import com.creativegrpcx.cutetownlife.feature.world.Facing
import com.creativegrpcx.cutetownlife.feature.world.GoalRowUi
import com.creativegrpcx.cutetownlife.feature.world.GoalsUi
import com.creativegrpcx.cutetownlife.feature.world.HudUi
import com.creativegrpcx.cutetownlife.feature.world.InReach
import com.creativegrpcx.cutetownlife.feature.world.LineKind
import com.creativegrpcx.cutetownlife.feature.world.MORNING_TAG
import com.creativegrpcx.cutetownlife.feature.world.MorningCard
import com.creativegrpcx.cutetownlife.feature.world.NIGHT_TAG
import com.creativegrpcx.cutetownlife.feature.world.NightSheet
import com.creativegrpcx.cutetownlife.feature.world.PlotStage
import com.creativegrpcx.cutetownlife.feature.world.PlotUi
import com.creativegrpcx.cutetownlife.feature.world.SeasonRecap
import com.creativegrpcx.cutetownlife.feature.world.SummaryLine
import com.creativegrpcx.cutetownlife.feature.world.TIP_TAG
import com.creativegrpcx.cutetownlife.feature.world.TipUi
import com.creativegrpcx.cutetownlife.feature.world.TutorialStep
import com.creativegrpcx.cutetownlife.feature.world.Verb
import com.creativegrpcx.cutetownlife.feature.world.WORLD_TAG
import com.creativegrpcx.cutetownlife.feature.world.WakeUi
import com.creativegrpcx.cutetownlife.feature.world.WeatherIcon
import com.creativegrpcx.cutetownlife.feature.world.WorldScreen
import com.creativegrpcx.cutetownlife.feature.world.WorldUiState
import com.creativegrpcx.cutetownlife.feature.world.findPath
import com.creativegrpcx.cutetownlife.feature.world.haggleUi
import com.creativegrpcx.cutetownlife.feature.world.hotbarOf
import com.creativegrpcx.cutetownlife.feature.world.inReach
import com.creativegrpcx.cutetownlife.feature.world.plotInReach
import com.creativegrpcx.cutetownlife.feature.world.plotIndex
import com.creativegrpcx.cutetownlife.feature.world.seedPicker
import com.creativegrpcx.cutetownlife.feature.world.stallSheet
import com.creativegrpcx.cutetownlife.feature.world.worldModule
import com.creativegrpcx.cutetownlife.resources.Res
import java.io.File
import kotlin.math.abs
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem
import org.jetbrains.skia.EncodedImageFormat
import org.koin.core.context.GlobalContext
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module

/**
 * CTL-504: the app from the title into the world and back, on saves in okio's FakeFileSystem; CTL-607: through
 * character creation and Grandma Pilar's tips on days 1 and 2.
 */
@OptIn(ExperimentalTestApi::class)
class AppShellTest {
    private val fs = FakeFileSystem()

    @BeforeTest
    fun koin() {
        startKoin {
            modules(
                dataModule,
                setupModule,
                worldModule,
                settingsModule,
                playModule,
                appModule,
                module {
                    single { SaveStore(fs, "/saves".toPath()) }
                    single { SettingsStore(fs, "/saves".toPath()) }
                    single { PhotoStore(fs, "/saves".toPath()) }
                },
            )
        }
    }

    @AfterTest
    fun stop() {
        // A save still on the repository's serial dispatcher (the ON_STOP autosave as the test's composition goes,
        // a tip kept as shown) finishes before this one, so no file is open when they're counted.
        runBlocking { GlobalContext.get().get<GameRepository>().save() }
        stopKoin()
        fs.checkNoOpenFiles()
    }

    private val owner = object : ViewModelStoreOwner {
        override val viewModelStore = ViewModelStore()
    }

    @Test
    fun aNewFarmerGoesFromCreationThroughDayTwosTipsAndQuitComesBackToContinue() = runComposeUiTest {
        setContent { CompositionLocalProvider(LocalViewModelStoreOwner provides owner) { App() } }

        // First launch: New game and Settings, no Continue.
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasText("New game")).fetchSemanticsNodes().isNotEmpty() }
        assertTrue(onAllNodes(hasText("Continue")).fetchSemanticsNodes().isEmpty())
        onNodeWithText("New game").performClick()

        // CTL-607: character creation; the farmer is the default role and Bagong Nayon the default village.
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasText("New character")).fetchSemanticsNodes().isNotEmpty() }
        onNode(hasSetTextAction() and hasContentDescription("Name")).performTextInput("Juan")
        // CTL-874: bigger panel text puts Create below the fold; scroll to it as a player would.
        onNodeWithText("Create").performScrollTo().performClick()

        // CTL-506: the world screen's HUD on the first morning.
        waitUntil(timeoutMillis = 10_000) { onAllNodes(hasText("Dry 1 · Mon")).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("05:00").assertExists()
        // CTL-880: the Today chip (three goals of the day) under the clock, where the first-season goals were.
        onNode(hasContentDescription("Today 0/3", substring = true)).assertExists()
        val map = onNodeWithTag(WORLD_TAG)

        // Day 1's tips: moving, the context button, eating, the goals.
        fun tipShows(text: String) = onAllNodes(
            hasText(text, substring = true) and hasAnyAncestor(hasTestTag(TIP_TAG)),
        ).fetchSemanticsNodes().isNotEmpty()
        fun readTips(): Int {
            var read = 0
            while (onAllNodes(hasTestTag(TIP_TAG)).fetchSemanticsNodes().isNotEmpty()) {
                read++
                val last = tipShows("Got it")
                onNode(hasText(if (last) "Got it" else "Next") and hasAnyAncestor(hasTestTag(TIP_TAG))).performClick()
                // The repository keeps the tip as shown off the main thread: wait for the next one (or none).
                waitUntil(timeoutMillis = 5_000) {
                    if (last) {
                        onAllNodes(
                            hasTestTag(TIP_TAG),
                        ).fetchSemanticsNodes().isEmpty()
                    } else {
                        tipShows("${read + 1} of")
                    }
                }
            }
            return read
        }
        onNodeWithText("1 of 4").assertExists()
        assertEquals(4, readTips())

        // Frames by hand while a key is held (the walker asks for frames as long as something moves it).
        fun hold(key: Key, ms: Long) {
            mainClock.autoAdvance = false
            map.performKeyInput { keyDown(key) }
            mainClock.advanceTimeBy(ms)
            map.performKeyInput { keyUp(key) }
            mainClock.advanceTimeBy(100)
            mainClock.autoAdvance = true
            waitForIdle()
        }

        // From the studio's start (CTL-914: read from the map, never moved) across to the house door's column, then
        // north into the door, then to the bed. The walker moves WALK_PX_PER_S art px a second.
        val village = TiledMap.parse("village-v1", Res.readBytes("files/maps/village-v1.tmj").decodeToString())
        val start = village.spawns.getValue("player-start")
        val door = village.doors.first { it.targetMap == "house-1" }.rect
        val across = door.x + door.w / 2 - start.x
        if (across != 0) hold(if (across > 0) Key.D else Key.A, abs(across) * 1_000L / WALK_PX_PER_S)
        hold(Key.W, (start.y - door.bottom) * 1_000L / WALK_PX_PER_S + 500)
        waitUntil(timeoutMillis = 5_000) {
            onAllNodes(hasContentDescription("Enter")).fetchSemanticsNodes().isNotEmpty()
        }
        hold(Key.D, 500)
        hold(Key.W, 600)
        waitUntil(timeoutMillis = 5_000) {
            onAllNodes(hasContentDescription("Sleep")).fetchSemanticsNodes().isNotEmpty()
        }
        map.performKeyInput { pressKey(Key.E) }
        // CTL-876: before 18:00 the bed asks first; Sleep skips the rest of the day.
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasText("Sleep now?")).fetchSemanticsNodes().isNotEmpty() }
        onNode(
            hasText("Sleep") and
                hasAnyAncestor(SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, "Sleep now?")),
        ).performClick()
        // CTL-605: the night summary, then Sleep on it brings the morning card.
        waitUntil(timeoutMillis = 10_000) { onAllNodes(hasText("Dry 1 is done")).fetchSemanticsNodes().isNotEmpty() }
        onNode(hasText("Sleep") and hasAnyAncestor(hasTestTag(NIGHT_TAG))).performClick()
        onNodeWithTag(MORNING_TAG).assertExists()
        // The HUD follows once the neighbors' morning has run and the game is saved.
        waitUntil(timeoutMillis = 10_000) { onAllNodes(hasText("Dry 2 · Tue")).fetchSemanticsNodes().isNotEmpty() }
        // Day 2's tips (spoilage, the stall) come once the morning card is put away.
        onNodeWithTag(MORNING_TAG).performClick()
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag(TIP_TAG)).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("1 of 2").assertExists()
        assertEquals(2, readTips())

        // CTL-814: Esc opens the pause menu; Save and quit saves and goes back to the title.
        map.performKeyInput { pressKey(Key.Escape) }
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasText("Paused")).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Save and quit").performClick()

        waitUntil(timeoutMillis = 10_000) { onAllNodes(hasText("Continue")).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Juan · Bagong Nayon · Year 1 · Dry 2").assertExists()
        onNodeWithText("Continue").performClick()
        waitUntil(timeoutMillis = 10_000) { onAllNodes(hasText("Dry 2 · Tue")).fetchSemanticsNodes().isNotEmpty() }
    }

    /** The title and saves screens as PNGs in build/screens, for the PR. */
    @Test
    fun rendersTheScreens() {
        val out = File("build/screens").apply { mkdirs() }
        val last = ContinueGame(1, "Juan · Bagong Nayon · Year 1 · Dry 3")
        val slots = listOf(
            SlotUi(1, true, listOf("Juan · Farmer", "Bagong Nayon · Year 1 · Dry 3", "₱1,500 · 1h 05m")),
            SlotUi(2, false, listOf("Empty slot")),
            SlotUi(3, false, listOf("Empty slot")),
        )
        render(out, "title-first-launch", 360, 760) { TitleScreen(TitleUiState(loading = false), "0.1.0") {} }
        render(out, "title", 360, 760) {
            TitleScreen(TitleUiState(loading = false, continueGame = last, showSaves = true), "0.1.0") {}
        }
        render(out, "title-landscape", 760, 360) {
            TitleScreen(TitleUiState(loading = false, continueGame = last, showSaves = true), "0.1.0") {}
        }
        render(out, "saves", 360, 760) { SavesScreen(SavesUiState(slots, selected = 1), {}, {}) }
        render(out, "saves-landscape", 760, 360) { SavesScreen(SavesUiState(slots, selected = 1), {}, {}) }
        val create = CreateUiState(
            slot = 1,
            name = "Ana2",
            nameError = "Letters and spaces only.",
            lookRows = listOf(
                LookRow("skin", "Skin", "Body", 0, 1, "Colour 6", 5, 8),
                LookRow("hair", "Hair", "Wavy", 0, 15, "Black", 0, 14),
                LookRow("top", "Top", "Basic", 0, 11, "Colour 6", 5, 10),
            ),
            look = listOf("body/5", "eyes/4", "clothes/basic-5", "hair/wavy-0"),
        )
        render(out, "create", 360, 760) { CreateScreen(create, {}, {}) }
        render(out, "create-landscape", 760, 360) { CreateScreen(create.copy(name = "Ana", nameError = null), {}, {}) }
    }

    /**
     * CTL-506: the world screen with the HUD (portrait, landscape, desktop); CTL-605's night summary, pass-out screen
     * and morning cards (a day, a season's first), with
     * the placeholder atlas, and with the fetched one when `files/atlas/` has it (that image shows purchased art:
     * build/ only, never git).
     */
    @Test
    fun rendersTheWorld() {
        val out = File("build/screens").apply { mkdirs() }
        val hud = HudUi("06:00", false, "Dry 1 · Mon", WeatherIcon.Clear, "₱1,500", 82, 100)
        val day = WorldUiState(loading = false, hud = hud)
        val dusk = day.copy(hud = hud.copy(time = "00:40", afterMidnight = true, weather = WeatherIcon.ClearNight))
        val night = day.copy(night = SAMPLE_NIGHT)
        val wake = day.copy(wake = WakeUi("₱100", 90, 70, canAfford = true))
        val morning = day.copy(
            morning = MorningCard(
                "Dry 2 · Tue",
                WeatherIcon.Rain,
                "Rain all day: the plots are watered",
                listOf("Typhoon on Dry 5, in 3 days", "Fuel hike starts: goods from outside cost more"),
            ),
        )
        val season = day.copy(
            morning = MorningCard(
                "Rainy season",
                WeatherIcon.Clear,
                "Clear: water your crops",
                emptyList(),
                SeasonRecap(
                    "Year 1 · day 1 of 28",
                    listOf("Earned ₱18,420"),
                    "Rain most days waters the plots for you. Watch for the first storms.",
                    listOf("Land tax and permits were paid last night"),
                ),
            ),
        )
        val placeholder = { _: String -> Atlas.Placeholder }
        render(out, "world-portrait", 360, 760, frames = 20) { World(day, "village-v1", placeholder) }
        render(out, "world-landscape", 760, 360, frames = 20) { World(day, "village-v1", placeholder) }
        render(out, "world-desktop", 640, 360, frames = 20) { World(dusk, "village-v1", placeholder) }
        render(out, "world-house-night", 760, 360, frames = 20) { World(night, "house-1", placeholder) }
        render(out, "world-night-portrait", 360, 760, frames = 20) { World(night, "house-1", placeholder) }
        render(out, "world-wake", 360, 760, frames = 20) { World(wake, "house-1", placeholder) }
        render(out, "world-morning", 360, 760, frames = 20) { World(morning, "house-1", placeholder) }
        render(out, "world-season", 760, 360, frames = 20) { World(season, "house-1", placeholder) }
        render(out, "world-atlas", 760, 360, frames = 20) { World(day, "village-v1") }
        val goals = GoalsUi(
            "Goals 1/3",
            listOf(
                GoalRowUi("Harvest 50 kg", "50 / 50 kg", 1f, true),
                GoalRowUi("Sell at your stall on 5 days", "1 / 5 days", 0.2f, false),
                GoalRowUi("Save ₱5,000", "₱1,500 / ₱5,000", 0.3f, false),
            ),
            "Finish all three for a tier 2 watering can.",
        )
        val tip = day.copy(
            goals = goals,
            tip = TipUi(
                TutorialStep.MOVE,
                listOf(
                    "Welcome to Bagong Nayon, Juan! I'm Grandma Pilar.",
                    "Drag on the left half of the screen to walk, or tap where you want to go.",
                ),
                1,
                4,
            ),
        )
        render(out, "tutorial-tip", 360, 760, frames = 20) { World(tip, "village-v1", placeholder) }
        render(out, "tutorial-tip-landscape", 760, 360, frames = 20) { World(tip, "village-v1", placeholder) }
        render(out, "tutorial-goals", 360, 760, frames = 20) {
            World(day.copy(goals = goals, goalsOpen = true), "village-v1", placeholder)
        }
        render(out, "tutorial-skip", 360, 760, frames = 20) {
            World(tip.copy(skipConfirm = true), "village-v1", placeholder)
        }
        assertTrue(File(out, "world-portrait.png").length() > 0)
    }

    /** CTL-506 on the real maps: from the village start there is a walk to your door, and inside one to the bed. */
    @Test
    fun theRealMapsLeadHomeToBed() = runTest {
        suspend fun load(id: String) = TiledMap.parse(id, Res.readBytes("files/maps/$id.tmj").decodeToString())
        val village = load("village-v1")
        val start = village.tileAt(village.spawns.getValue("player-start"))
        val door = village.doors.first { it.targetMap == "house-1" }
        val doorTile = village.tileAt(PixelPoint(door.rect.x + door.rect.w / 2, door.rect.y + door.rect.h / 2))
        assertNotNull(findPath(CollisionGrid.of(village), start, doorTile), "start -> house door")
        val besideDoor = village.tileAt(village.spawns.getValue("house-door"))
        assertEquals(Verb.Enter, inReach(village, besideDoor, Clock.at(9, 0))?.verb)
        assertEquals(Verb.Sleep, inReach(village, besideDoor, Clock.at(19, 0))?.verb)

        val house = load("house-1")
        val grid = CollisionGrid.of(house)
        val entry = house.tileAt(house.spawns.getValue("door"))
        val wake = house.tileAt(house.spawns.getValue("wake"))
        assertNotNull(findPath(grid, entry, wake), "house door -> bed")
        assertEquals(Verb.Sleep, inReach(house, wake, Clock.at(9, 0))?.verb)
    }

    /** CTL-602: the village's 30 plots lie in the field, walkable while empty, each with a free tile beside it. */
    @Test
    fun theRealVillageHasItsPlotsInTheField() = runTest {
        val village = TiledMap.parse("village-v1", Res.readBytes("files/maps/village-v1.tmj").decodeToString())
        val grid = CollisionGrid.of(village)
        val plots = village.interactables.filter { it.plotIndex != null }.sortedBy { it.plotIndex }
        assertEquals((0 until 30).toList(), plots.map { it.plotIndex })
        val field = village.places.getValue("Your farm")
        val start = village.tileAt(village.spawns.getValue("player-start"))
        // All 30 planted: each still has a walkable tile around it (plotInReach looks all round), reached from start.
        val planted = plots.map { village.tileAt(PixelPoint(it.rect.x, it.rect.y)) }.toSet()
        planted.forEachIndexed { i, tile ->
            assertTrue(village.rectOf(tile).let { r -> r.x >= field.x && r.bottom <= field.bottom }, "plot $i")
            assertTrue(grid.isWalkable(tile), "plot $i is walkable while empty")
            val beside = (-1..1).flatMap { dx -> (-1..1).map { dy -> Tile(tile.x + dx, tile.y + dy) } } - tile
            assertTrue(
                beside.any { findPath(grid, start, it, planted) != null },
                "plot $i can be reached with every plot planted",
            )
        }
        // The first plots a farmer leases are nearest the house.
        // CTL-914: the studio's village (its field west of the plaza, plots 0 to 5 in the front row).
        assertEquals(Tile(5, 25), planted.first())
        val reach = plotInReach(village, Tile(5, 26), Facing.Up, leased = 4)
        assertEquals(0, reach?.plotIndex)
    }

    /** CTL-808: the real village has one butcher's coop and one pen, each reached from a walkable tile beside it. */
    @Test
    fun theRealVillageHasTheButchersCoopAndPen() = runTest {
        val village = TiledMap.parse("village-v1", Res.readBytes("files/maps/village-v1.tmj").decodeToString())
        val grid = CollisionGrid.of(village)
        for (kind in listOf("coop", "pen")) {
            val thing = village.interactables.single { it.kind == kind }
            val first = village.tileAt(PixelPoint(thing.rect.x, thing.rect.y))
            val last = village.tileAt(PixelPoint(thing.rect.right - 1, thing.rect.bottom - 1))
            val beside = (first.y - 1..last.y + 1).flatMap { y -> (first.x - 1..last.x + 1).map { x -> Tile(x, y) } }
                .filter { it.x !in first.x..last.x || it.y !in first.y..last.y }
                .filter { grid.isWalkable(it) }
            val reached = beside.firstOrNull { inReach(village, it, Clock.at(9, 0))?.interactable?.kind == kind }
            assertNotNull(reached, "a walkable tile beside the $kind finds it in reach")
            assertEquals(Verb.FeedAll, inReach(village, reached, Clock.at(9, 0))?.verb)
        }
    }

    /** CTL-602: the farm with plots in every stage, the target cursor, a disabled reason and the seed picker. */
    @Test
    fun rendersTheFarm() = runTest {
        val out = File("build/screens").apply { mkdirs() }
        val village = TiledMap.parse("village-v1", Res.readBytes("files/maps/village-v1.tmj").decodeToString())
        val state = GameState.newSolo(seed = 1, role = Role.FARMER)
        val player = state.players.first { it.human }
        val hud = HudUi("07:20", false, "Dry 1", WeatherIcon.Clear, "₱1,410", 88, 100)
        val plots = listOf(
            PlotUi(0, Tile(5, 25), PlotStage.Ready, "tomato"),
            PlotUi(1, Tile(6, 25), PlotStage.Watered, "corn"),
            PlotUi(2, Tile(7, 25), PlotStage.Dry, "eggplant"),
            PlotUi(3, Tile(8, 25), PlotStage.Empty),
        )
        val at = PixelPoint(7 * 16 + 8, 26 * 16 + 12)
        val thing = { i: Int -> village.interactables.first { it.plotIndex == i } }
        val water = InReach(
            Verb.Water,
            interactable = thing(2),
            plot = 2,
            blocked = Blocked("Needs can", "Hold the watering can to water this plot."),
        )
        // The hoe used a little, the can worn: its bar is amber (D-401).
        val tools = mapOf(Tool.HOE to HeldTool(condition = 80), Tool.WATERING_CAN to HeldTool(condition = 40))
        val farm = WorldUiState(
            loading = false,
            hud = hud,
            plots = plots,
            inReach = water,
            facing = Facing.Up,
            hotbar = hotbarOf(state, player.copy(tools = tools)),
        )
        val harvest = farm.copy(
            inReach = InReach(Verb.Harvest, interactable = thing(0), plot = 0, cost = "5 min · 3 stamina"),
        )
        val picker = farm.copy(inReach = null, seedPicker = seedPicker(state, player, 3))
        val placeholder = { _: String -> Atlas.Placeholder }
        render(out, "farm-needs-can", 360, 760, frames = 20) { World(farm, "village-v1", placeholder, at) }
        render(out, "farm-harvest", 760, 360, frames = 20) { World(harvest, "village-v1", placeholder, at) }
        render(out, "farm-seed-picker", 360, 760, frames = 20) { World(picker, "village-v1", placeholder, at) }
        render(out, "farm-seed-picker-landscape", 760, 360, frames = 20) {
            World(picker, "village-v1", placeholder, at)
        }
        render(out, "farm-atlas", 760, 360, frames = 20) { World(harvest, "village-v1", at = at) }
        assertTrue(File(out, "farm-seed-picker.png").length() > 0)
    }

    /** CTL-604: the real village's stall is in reach from the plaza; the stall sheet and a haggler, rendered. */
    // CTL-810: the real village's jobs board, beside the Village Hall door, is in reach from the plaza below it.
    @Test
    fun theJobsBoardIsInReachOnThePlaza() = runTest {
        val village = TiledMap.parse("village-v1", Res.readBytes("files/maps/village-v1.tmj").decodeToString())
        val board = village.interactables.single { it.kind == "jobs" }
        val below = village.tileAt(PixelPoint(board.rect.x + 8, board.rect.bottom + 8))
        assertTrue(CollisionGrid.of(village).isWalkable(below))
        // Off a festival day: the festival's table and cart (CTL-868) are hidden, as the world hides them.
        val offFestival = { thing: Interactable -> "festival" in thing.properties }
        assertEquals(Verb.Jobs, inReach(village, below, Clock.at(9, 0), hidden = offFestival)?.verb)
    }

    @Test
    fun rendersTheStallAndAHaggler() = runTest {
        val out = File("build/screens").apply { mkdirs() }
        val village = TiledMap.parse("village-v1", Res.readBytes("files/maps/village-v1.tmj").decodeToString())
        val stall = village.interactables.single { it.kind == "stall" }
        val above = village.tileAt(PixelPoint(stall.rect.x, stall.rect.y - 8))
        assertTrue(CollisionGrid.of(village).isWalkable(above))
        assertEquals(Verb.Stall, inReach(village, above, Clock.at(7, 0))?.verb)

        val start = GameState.newSolo(seed = 1, role = Role.VENDOR)
        val vendor = start.players.first { it.human }.let {
            it.copy(clock = Clock.at(5, 30), inventory = Inventory.of(ItemIds.TOMATO to 40L, ItemIds.RICE to 20L))
        }
        val state = reduce(
            start.copy(players = start.players.map { if (it.id == vendor.id) vendor else it }),
            PlayerAction(vendor.id, Action.StockStall(ItemIds.TOMATO, 20, Tier.FAIR)),
        ).state
        val player = state.players.first { it.id == vendor.id }.copy(clock = Clock.at(8, 40))
        val hud = HudUi("08:40", false, "Dry 1", WeatherIcon.Clear, "₱2,980", 94, 100)
        val at = PixelPoint(above.x * 16 + 8, above.y * 16 + 12)
        val sheet = WorldUiState(
            loading = false,
            hud = hud,
            hotbar = hotbarOf(state, player),
            stall = state.stallSheet(player, ItemIds.RICE, null, Tier.CHEAP),
        )
        val haggler = sheet.copy(haggle = state.haggleUi(player, Haggle(0, 4, ItemIds.TOMATO, Tier.FAIR, 88)))
        val placeholder = { _: String -> Atlas.Placeholder }
        render(out, "stall-sheet", 360, 760, frames = 20) { World(sheet, "village-v1", placeholder, at) }
        render(out, "stall-sheet-landscape", 760, 360, frames = 20) { World(sheet, "village-v1", placeholder, at) }
        render(out, "stall-haggle", 360, 760, frames = 20) { World(haggler, "village-v1", placeholder, at) }
        assertTrue(File(out, "stall-haggle.png").length() > 0)
    }

    /** The world screen on [mapId] at its start, or [at] (the maps are copied into the app's resources). */
    @Composable
    private fun World(
        state: WorldUiState,
        mapId: String,
        atlas: (String) -> Atlas? = { null },
        at: PixelPoint? = null,
    ) {
        val map by produceState<TiledMap?>(null) {
            value = TiledMap.parse(mapId, Res.readBytes("files/maps/$mapId.tmj").decodeToString())
        }
        map?.let { map ->
            val spawn = at ?: map.spawns["player-start"] ?: map.spawns.getValue("wake")
            WorldScreen(
                state.copy(map = map, arrival = Arrival(mapId, spawn, 1), tile = map.tileAt(spawn)),
                onAction = {},
                loadAtlas = { atlas(mapId) ?: Atlas.load(read = { Res.readBytes(it) }) },
            )
        }
    }

    private fun render(
        out: File,
        name: String,
        width: Int,
        height: Int,
        frames: Int = 1,
        content: @Composable () -> Unit,
    ) {
        val png = ImageComposeScene(width * 2, height * 2, density = Density(2f)) {
            CuteTownTheme(scale = PixelScale.Phone) { content() }
        }.use { scene ->
            // Later frames let the world screen finish loading its map and atlas.
            repeat(frames - 1) {
                scene.render(it * 16_666_667L)
                Thread.sleep(20)
            }
            scene.render(frames * 16_666_667L).encodeToData(EncodedImageFormat.PNG)!!.bytes
        }
        File(out, "$name.png").writeBytes(png)
    }
}

/** A night with stall sales, a market buy, a spoiled item and a storm warning (D-105, D-206), for the renders. */
private val SAMPLE_NIGHT = NightSheet(
    title = "Dry 1 is done",
    stall = listOf(
        SummaryLine("Tomato · Fair · 30 of 30", 2_550, LineKind.Income),
        SummaryLine("Cabbage · Cheap · 14 of 20", 770, LineKind.Income),
        SummaryLine("Sales tax", -66, LineKind.Cost),
        SummaryLine("Rent", -100, LineKind.Cost),
    ),
    today = listOf(SummaryLine("Bought at the market", -1_900, LineKind.Cost)),
    total = SummaryLine("Today", 1_254, LineKind.Total),
    goods = listOf(
        SummaryLine("6 kg cabbage back to the bag"),
        SummaryLine("2 kg chicken meat spoiled", kind = LineKind.Danger),
    ),
    growth = listOf(SummaryLine("Business +64 XP"), SummaryLine("Business 2!", kind = LineKind.Income)),
    storms = listOf("Typhoon lands Dry 5, in 4 days: crops −40%"),
    cashNow = SummaryLine("Cash now", 2_754, LineKind.Total),
    owed = null,
    tomorrow = "Dry 2 · Tue · Rain",
    wake = "Wake at 05:00 with full stamina",
)

/** The world walker's speed in art px a second (WorldScreen's SPEED). */
private const val WALK_PX_PER_S = 64
