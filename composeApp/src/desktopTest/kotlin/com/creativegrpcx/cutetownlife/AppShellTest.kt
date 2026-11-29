package com.creativegrpcx.cutetownlife

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import com.creativegrpcx.cutetownlife.core.data.dataModule
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import com.creativegrpcx.cutetownlife.core.designsystem.PixelScale
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.saves.SaveStore
import com.creativegrpcx.cutetownlife.feature.setup.ContinueGame
import com.creativegrpcx.cutetownlife.feature.setup.SavesScreen
import com.creativegrpcx.cutetownlife.feature.setup.SavesUiState
import com.creativegrpcx.cutetownlife.feature.setup.SlotUi
import com.creativegrpcx.cutetownlife.feature.setup.TitleScreen
import com.creativegrpcx.cutetownlife.feature.setup.TitleUiState
import com.creativegrpcx.cutetownlife.feature.setup.setupModule
import com.creativegrpcx.cutetownlife.world.WorldPlaceholder
import com.creativegrpcx.cutetownlife.world.WorldUiState
import com.creativegrpcx.cutetownlife.world.worldModule
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertTrue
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

        waitUntil(timeoutMillis = 10_000) {
            onAllNodes(hasText("Juan · Bagong Nayon")).fetchSemanticsNodes().isNotEmpty()
        }
        onNodeWithText("Sleep").performClick()
        waitUntil(timeoutMillis = 10_000) {
            onAllNodes(hasText("Year 1 · Dry 2", substring = true)).fetchSemanticsNodes().isNotEmpty()
        }
        onNodeWithText("Save and quit").performClick()

        waitUntil(timeoutMillis = 10_000) { onAllNodes(hasText("Continue")).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Juan · Bagong Nayon · Year 1 · Dry 2").assertExists()
        onNodeWithText("Continue").performClick()
        waitUntil(timeoutMillis = 10_000) {
            onAllNodes(hasText("Juan · Bagong Nayon")).fetchSemanticsNodes().isNotEmpty()
        }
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
     * CTL-505: the world screen draws the village (maps copied into the app's resources) with the placeholder atlas,
     * and with the fetched one when `files/atlas/` has it (that image shows purchased art: build/ only, never git).
     */
    @Test
    fun rendersTheVillage() {
        val out = File("build/screens").apply { mkdirs() }
        val world = WorldUiState(
            loading = false,
            who = "Juan · Bagong Nayon",
            date = "Year 1 · Dry 1",
            clock = "06:00",
            cash = "₱1,500",
            stamina = "100 stamina",
        )
        render(out, "world-placeholder", 760, 360, frames = 20) {
            WorldPlaceholder(world, {}, loadAtlas = { Atlas.Placeholder })
        }
        render(out, "world-atlas", 760, 360, frames = 20) { WorldPlaceholder(world, {}) }
        render(out, "world-atlas-whole", 760, 360, frames = 20) { WorldPlaceholder(world.copy(overview = true), {}) }
        assertTrue(File(out, "world-placeholder.png").length() > 0)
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
