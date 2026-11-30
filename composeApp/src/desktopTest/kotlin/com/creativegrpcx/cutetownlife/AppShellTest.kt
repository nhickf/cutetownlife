package com.creativegrpcx.cutetownlife

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import com.creativegrpcx.cutetownlife.core.data.dataModule
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import com.creativegrpcx.cutetownlife.core.designsystem.PixelScale
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.render.CollisionGrid
import com.creativegrpcx.cutetownlife.core.render.PixelPoint
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import com.creativegrpcx.cutetownlife.core.saves.SaveStore
import com.creativegrpcx.cutetownlife.feature.setup.ContinueGame
import com.creativegrpcx.cutetownlife.feature.setup.SavesScreen
import com.creativegrpcx.cutetownlife.feature.setup.SavesUiState
import com.creativegrpcx.cutetownlife.feature.setup.SlotUi
import com.creativegrpcx.cutetownlife.feature.setup.TitleScreen
import com.creativegrpcx.cutetownlife.feature.setup.TitleUiState
import com.creativegrpcx.cutetownlife.feature.setup.setupModule
import com.creativegrpcx.cutetownlife.feature.world.Arrival
import com.creativegrpcx.cutetownlife.feature.world.HudUi
import com.creativegrpcx.cutetownlife.feature.world.NightCard
import com.creativegrpcx.cutetownlife.feature.world.Verb
import com.creativegrpcx.cutetownlife.feature.world.WORLD_TAG
import com.creativegrpcx.cutetownlife.feature.world.WakeUi
import com.creativegrpcx.cutetownlife.feature.world.WeatherIcon
import com.creativegrpcx.cutetownlife.feature.world.WorldScreen
import com.creativegrpcx.cutetownlife.feature.world.WorldUiState
import com.creativegrpcx.cutetownlife.feature.world.findPath
import com.creativegrpcx.cutetownlife.feature.world.inReach
import com.creativegrpcx.cutetownlife.feature.world.worldModule
import com.creativegrpcx.cutetownlife.resources.Res
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import okio.FileSystem
import okio.Path.Companion.toOkioPath
import org.jetbrains.skia.EncodedImageFormat
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module

/** CTL-504: the app from the title into the world placeholder and back, on saves in a temp folder. */
@OptIn(ExperimentalTestApi::class)
class AppShellTest {
    // Not okio's FakeFileSystem: it is built on kotlinx-datetime 0.6, and the app gets 0.7 (no Clock) from material3.
    private val root = Files.createTempDirectory("ctl-saves").toFile()

    @BeforeTest
    fun koin() {
        startKoin {
            modules(
                dataModule,
                setupModule,
                worldModule,
                appModule,
                module { single { SaveStore(FileSystem.SYSTEM, root.toOkioPath()) } },
            )
        }
    }

    @AfterTest
    fun stop() {
        stopKoin()
        root.deleteRecursively()
    }

    private val owner = object : ViewModelStoreOwner {
        override val viewModelStore = ViewModelStore()
    }

    @Test
    fun newGameGoesIntoTheWorldAndQuitComesBackToContinue() = runComposeUiTest {
        setContent { CompositionLocalProvider(LocalViewModelStoreOwner provides owner) { App() } }

        // First launch: New game and Settings, no Continue.
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasText("New game")).fetchSemanticsNodes().isNotEmpty() }
        assertTrue(onAllNodes(hasText("Continue")).fetchSemanticsNodes().isEmpty())
        onNodeWithText("New game").performClick()

        // CTL-506: the world screen's HUD on the first morning.
        waitUntil(timeoutMillis = 10_000) { onAllNodes(hasText("Dry 1")).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("05:00").assertExists()
        val map = onNodeWithTag(WORLD_TAG)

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

        // North from the start into your house's door, then to the bed.
        hold(Key.W, 1_000)
        waitUntil(timeoutMillis = 5_000) {
            onAllNodes(hasContentDescription("Enter")).fetchSemanticsNodes().isNotEmpty()
        }
        hold(Key.D, 500)
        hold(Key.W, 600)
        waitUntil(timeoutMillis = 5_000) {
            onAllNodes(hasContentDescription("Sleep")).fetchSemanticsNodes().isNotEmpty()
        }
        map.performKeyInput { pressKey(Key.E) }
        waitUntil(timeoutMillis = 10_000) { onAllNodes(hasText("Good morning")).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Night of Dry 1").assertExists()
        onNodeWithText("Good morning").performClick()
        // The HUD follows once the neighbors' morning has run and the game is saved.
        waitUntil(timeoutMillis = 10_000) { onAllNodes(hasText("Dry 2")).fetchSemanticsNodes().isNotEmpty() }

        // Esc saves and goes back to the title (the pause menu comes later).
        map.performKeyInput { pressKey(Key.Escape) }

        waitUntil(timeoutMillis = 10_000) { onAllNodes(hasText("Continue")).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Juan · Bagong Nayon · Year 1 · Dry 2").assertExists()
        onNodeWithText("Continue").performClick()
        waitUntil(timeoutMillis = 10_000) { onAllNodes(hasText("Dry 2")).fetchSemanticsNodes().isNotEmpty() }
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
    }

    /**
     * CTL-506: the world screen with the HUD (portrait, landscape, desktop), the night card and the wake choice, with
     * the placeholder atlas, and with the fetched one when `files/atlas/` has it (that image shows purchased art:
     * build/ only, never git).
     */
    @Test
    fun rendersTheWorld() {
        val out = File("build/screens").apply { mkdirs() }
        val hud = HudUi("06:00", false, "Dry 1", WeatherIcon.Clear, "₱1,500", 82, 100)
        val day = WorldUiState(loading = false, hud = hud)
        val dusk = day.copy(hud = hud.copy(time = "00:40", afterMidnight = true, weather = WeatherIcon.ClearNight))
        val night = day.copy(
            night = NightCard("Night of Dry 1", listOf("Earned ₱0", "Spent ₱140", "Today -₱140", "Tomorrow: rain")),
        )
        val wake = day.copy(wake = WakeUi("₱100", 90, 70))
        val placeholder = { _: String -> Atlas.Placeholder }
        render(out, "world-portrait", 360, 760, frames = 20) { World(day, "village-v1", placeholder) }
        render(out, "world-landscape", 760, 360, frames = 20) { World(day, "village-v1", placeholder) }
        render(out, "world-desktop", 640, 360, frames = 20) { World(dusk, "village-v1", placeholder) }
        render(out, "world-house-night", 760, 360, frames = 20) { World(night, "house-1", placeholder) }
        render(out, "world-wake", 360, 760, frames = 20) { World(wake, "house-1", placeholder) }
        render(out, "world-atlas", 760, 360, frames = 20) { World(day, "village-v1") }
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

    /** The world screen on [mapId] at its start (the maps are copied into the app's resources). */
    @Composable
    private fun World(state: WorldUiState, mapId: String, atlas: (String) -> Atlas? = { null }) {
        val map by produceState<TiledMap?>(null) {
            value = TiledMap.parse(mapId, Res.readBytes("files/maps/$mapId.tmj").decodeToString())
        }
        map?.let { map ->
            val spawn = map.spawns["player-start"] ?: map.spawns.getValue("wake")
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
