package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import com.creativegrpcx.cutetownlife.core.designsystem.LocalDesktopSheets
import com.creativegrpcx.cutetownlife.core.designsystem.PixelToast
import com.creativegrpcx.cutetownlife.core.designsystem.Primitives
import com.creativegrpcx.cutetownlife.core.designsystem.SheetLayout
import com.creativegrpcx.cutetownlife.core.designsystem.ThemeMode
import com.creativegrpcx.cutetownlife.core.designsystem.ToastMessage
import com.creativegrpcx.cutetownlife.core.designsystem.ToastType
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.render.PixelPoint
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import com.creativegrpcx.cutetownlife.core.sim.Franchise
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Holder
import com.creativegrpcx.cutetownlife.core.sim.Office
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Seat
import com.creativegrpcx.cutetownlife.core.sim.TownLevel
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import com.creativegrpcx.cutetownlife.core.ui.cleanUpToast
import com.creativegrpcx.cutetownlife.core.ui.dayLabel
import java.io.File
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image

/**
 * Renders growing pains on screen (CTL-1027) to docs/screenshots/CTL-1027, Light and Dusk, portrait (412 x 915) and
 * landscape (915 x 412): the Chief's desk rows and the Franchise cap and Quarry quota pages, the river's Clean up
 * button with its toast, and the Village Daily's pain news. Our art and placeholders only.
 */
class GrowingPainsCtl1027ScreenshotTest {
    private val root = designRepoRoot()
    private val out = File(root, "docs/screenshots/CTL-1027").apply { mkdirs() }

    private val iconAtlas: Atlas by lazy {
        val dir = File(root, "docs/design/atlas")
        val image = Image.makeFromEncoded(File(dir, "our-art-v34.png").readBytes()).toComposeImageBitmap()
        val sprites = Atlas.parse(File(dir, "our-art-v34.json").readText())
            .filterKeys { it.startsWith("Emote/") || it.startsWith("Mark/") || it.startsWith("Icon/") }
        Atlas(image = image, sprites = sprites)
    }

    private fun deskAtlas(): Atlas {
        val dir = File(root, "docs/design/atlas")
        val image = Image.makeFromEncoded(File(dir, "our-art-v32.png").readBytes()).toComposeImageBitmap()
        return Atlas(image = image, sprites = Atlas.parse(File(dir, "our-art-v32.json").readText()))
    }

    private fun GameState.human(): Player = players.first { it.human }

    /** A City on day 40, 10:00; the human is Chief; the river is polluted and four franchises run (traffic). */
    private fun city(): GameState {
        val start = GameState.newSolo(seed = 1, role = Role.WORKER)
            .copy(date = GameDate(40), villageFund = 32_400, townLevel = TownLevel.CITY, minedKg = listOf(2_000L))
        val id = start.human().id
        return start.copy(
            offices = start.offices.copy(chief = Holder.Player(id)),
            players = start.players.map {
                val base = it.copy(franchise = Franchise(1), routeFranchise = Franchise(1))
                if (it.human) {
                    base.copy(clock = Clock.at(10, 0), cash = 4_250, reputation = 12, office = Office(Seat.CHIEF, 112))
                } else {
                    base
                }
            },
        )
    }

    private fun write(
        name: String,
        mode: ThemeMode,
        portrait: Boolean,
        tall: Boolean,
        content: @Composable () -> Unit,
    ) {
        val (w, h) = if (portrait) 412 to (if (tall) 1500 else 915) else 915 to (if (tall) 1700 else 412)
        val png = ImageComposeScene(width = w, height = h, density = Density(1f)) {
            CompositionLocalProvider(LocalDesktopSheets provides false) { CuteTownTheme(mode = mode) { content() } }
        }.use {
            it.render(0L)
            it.render(600_000_000L)
            it.render(1_200_000_000L).encodeToData(EncodedImageFormat.PNG)!!.bytes
        }
        val file = File(
            out,
            "$name-${if (mode == ThemeMode.Light) "light" else "dusk"}-" +
                "${if (portrait) "portrait" else "landscape"}.png",
        )
        file.writeBytes(png)
        assertTrue(file.length() > 0)
    }

    private fun each(name: String, tall: Boolean = false, content: @Composable (Boolean) -> Unit) {
        for (mode in listOf(ThemeMode.Light, ThemeMode.Dusk)) {
            for (portrait in listOf(true, false)) write(name, mode, portrait, tall) { content(portrait) }
        }
    }

    private fun world(state: GameState, view: ChiefDeskView): WorldUiState {
        val human = state.human()
        val map = TiledMap.parse("village-hall", File(root, "docs/design/maps/village-hall.tmj").readText())
        val desk = map.interactables.first { it.kind == CHIEF_DESK }
        return WorldUiState(
            loading = false,
            hud = HudUi(
                time = human.clock.toString(),
                afterMidnight = false,
                date = state.date.dayLabel,
                weather = WeatherIcon.Clear,
                cash = "₱4,250",
                stamina = human.stamina,
                maxStamina = 100,
            ),
            map = map,
            arrival = Arrival(map.id, PixelPoint(112, 80), serial = 1),
            inReach = InReach(Verb.Pass, interactable = desk),
            chiefDeskView = view,
            chiefDesk = state.chiefDesk(human, view),
        )
    }

    private fun desk(name: String, view: ChiefDeskView): ChiefDeskUi {
        val ui = world(city(), view)
        val atlas = deskAtlas()
        each(name, tall = true) { WorldScreen(ui, onAction = {}, loadAtlas = { atlas }) }
        return assertNotNull(ui.chiefDesk)
    }

    @Test
    fun deskRows() {
        val rows = desk("desk", ChiefDeskView()).rows
        assertTrue(rows.any { it.title == "Franchise cap" } && rows.any { it.title == "Quarry quota" })
    }

    @Test
    fun franchiseCapPage() {
        assertNotNull(desk("franchise-cap", ChiefDeskView(DeskPage.Franchise)).franchise)
    }

    @Test
    fun quarryQuotaPage() {
        assertNotNull(desk("quarry-quota", ChiefDeskView(DeskPage.Quota)).quota)
    }

    @Test
    fun cleanUpButtonAndToast() {
        val state = city()
        val me = state.human()
        val ready = state.cleanUpVerb(me)
        assertTrue(ready.verb == Verb.CleanUp)
        val tired = state.cleanUpVerb(me.copy(stamina = 0))
        val atlas = iconAtlas
        each("clean-up-button") {
            Box(Modifier.fillMaxSize().background(Primitives.Leaf500)) {
                PixelToast(
                    ToastMessage(cleanUpToast(3, 5), ToastType.Positive),
                    Modifier.align(Alignment.TopCenter).padding(top = 40.dp),
                )
                Column(
                    Modifier.align(Alignment.BottomCenter).padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    ContextButton(ready, "", atlas, keyHint = false, onClick = {})
                    ContextButton(tired, "", atlas, keyHint = false, onClick = {})
                }
            }
        }
    }

    @Test
    fun villageDailyPainNews() {
        val paper = city().villageDaily()
        assertTrue(paper.news.size >= 3)
        each("village-daily", tall = true) { portrait ->
            Box(Modifier.fillMaxSize().background(Primitives.Leaf500), contentAlignment = Alignment.BottomCenter) {
                PhoneSheetView(
                    PhoneSheet.Paper(paper),
                    layout = if (portrait) SheetLayout.Bottom else SheetLayout.Side,
                ) {}
            }
        }
    }
}
