package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import com.creativegrpcx.cutetownlife.core.designsystem.ThemeMode
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.ContestKind
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.render.MapView
import com.creativegrpcx.cutetownlife.core.render.PixelPoint
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import com.creativegrpcx.cutetownlife.core.sim.ContestPlace
import com.creativegrpcx.cutetownlife.core.sim.ContestResult
import com.creativegrpcx.cutetownlife.core.sim.Quality
import java.io.File
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image

/**
 * Renders the festival day (CTL-868, D-901, D-902) to docs/screenshots/CTL-868, Light and Dusk, phone (412 x 915) and
 * landscape (915 x 412): the plaza at 12:30 on the Planting Festival with the bunting and the contest table, a judged
 * contest sheet, the timing bar mid-run, the "Your run" card and the results card. No pack art: the map's tiles are
 * placeholder boxes and the atlas is our own art (v23, in git).
 */
class FestivalScreenshotTest {
    private val docs = File(System.getProperty("screenshotsOut") ?: "../../docs/screenshots").parentFile
    private val out = File(docs, "screenshots/CTL-868").apply { mkdirs() }
    private val atlas = ourArtAtlas()

    private val modes = listOf(ThemeMode.Light to "light", ThemeMode.Dusk to "dusk")
    private val sizes = listOf("phone" to (412 to 915), "landscape" to (915 to 412))

    private fun both(name: String, align: Alignment = Alignment.BottomCenter, content: @Composable () -> Unit) {
        for ((mode, suffix) in modes) {
            for ((size, dims) in sizes) {
                val png = ImageComposeScene(width = dims.first, height = dims.second, density = Density(1f)) {
                    CuteTownTheme(mode) { Box(Modifier.fillMaxSize(), contentAlignment = align) { content() } }
                }.use { it.render(0L).encodeToData(EncodedImageFormat.PNG)!!.bytes }
                val file = File(out, "$name-$suffix-$size.png")
                file.writeBytes(png)
                assertTrue(file.length() > 0)
            }
        }
    }

    @Test
    fun rendersThePlazaOnTheFestival() {
        val dress = assertNotNull(festivalDress(GameDate(31), Clock.at(12, 30)))
        val village = TiledMap.parse("village-v1", File(docs, "design/maps/village-v1.tmj").readText())
            .withFestival(dress)
        assertTrue(village.interactables.any { it.properties["use"] == CONTEST })
        val focus = PixelPoint(376, 232)
        both("plaza-planting-festival", Alignment.Center) {
            MapView(village, atlas, focus, Modifier.fillMaxSize(), unitPx = 2)
        }
    }

    private fun judged() = ContestSheet(
        title = "Best crop",
        subtitle = "Harvest Fair · run by Rudy",
        kind = ContestKind.JUDGED,
        rule = "Quality first, then freshness: Gold 60, Silver 40, Normal 20, up to 16 for freshness, 10 for care",
        prizes = "Prizes ₱800 · ₱400 · ₱200",
        closes = "Entries close at 18:00",
        rows = listOf(
            ContestRow("tomato", Quality.GOLD, "Tomato", 6, 86, selected = true),
            ContestRow("rice", Quality.SILVER, "Rice", 12, 66, selected = false),
            ContestRow("eggplant", Quality.NORMAL, "Eggplant", 4, 46, selected = false),
        ),
        canAct = true,
    )

    @Test
    fun rendersTheJudgedSheet() {
        val sheet = judged()
        both("contest-sheet") { ContestSheetView(sheet, run = null, onAction = {}) }
    }

    private fun played() = judged().copy(
        title = "Rice-planting race",
        subtitle = "Planting Festival · run by Grandma Pilar",
        kind = ContestKind.PLAYED,
        rows = emptyList(),
        cost = "60 min · 10 stamina",
        autoLabel = "Auto (score 60)",
    )

    @Test
    fun rendersTheTimingBarMidRun() {
        val sheet = played().copy(play = ContestPlay("Rice-planting race", rested = true, serial = 1, autoScore = 60))
        val run = ContestRunState(rested = true)
        run.advance(0.7f)
        run.beat()
        run.advance(0.1f)
        run.beat()
        run.advance(0.3f)
        run.beat()
        run.advance(0.7f)
        run.beat()
        run.advance(0.35f)
        both("timing-bar", Alignment.Center) { ContestSheetView(sheet, run, onAction = {}) }
    }

    @Test
    fun rendersTheYourRunCard() {
        val play = ContestPlay("Rice-planting race", rested = true, serial = 1, autoScore = 60, runScore = 78)
        val sheet = played().copy(play = play)
        val run = ContestRunState(rested = true)
        both("your-run", Alignment.Center) { ContestSheetView(sheet, run, onAction = {}) }
    }

    @Test
    fun rendersTheResultsCard() {
        val result = ContestResult(
            festival = "Planting Festival",
            contest = "Rice-planting race",
            organiser = "pilar",
            ranking = listOf(
                ContestPlace("n1", "Maria", 84, 1, prize = 800, reputation = 3),
                ContestPlace("me", "Juan", 78, 2, prize = 400, reputation = 2),
                ContestPlace("n2", "Ben", 70, 3, prize = 200, reputation = 1),
                ContestPlace("n3", "Ana", 61, 4),
            ),
        )
        val card = assertNotNull(contestResultsCard(result, "me"))
        both("results", Alignment.Center) { ContestResultsPanel(card, atlas, {}) }
    }

    /** Our own art (in git) as the atlas: the bunting, the table and the ribbons draw for real. */
    private fun ourArtAtlas(): Atlas {
        val dir = File(docs, "design/atlas")
        val json = File(dir, "our-art-v23.json").readText()
        val image = Image.makeFromEncoded(File(dir, "our-art-v23.png").readBytes()).toComposeImageBitmap()
        return Atlas(image = image, sprites = Atlas.parse(json))
    }
}
