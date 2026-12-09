package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import com.creativegrpcx.cutetownlife.core.designsystem.LocalDesktopSheets
import com.creativegrpcx.cutetownlife.core.designsystem.ThemeMode
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.render.PixelPoint
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.ProjectRun
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.TownProject
import com.creativegrpcx.cutetownlife.core.sim.build
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image

/**
 * Renders town projects on screen (CTL-933) to docs/screenshots/CTL-933, Light and Dusk, portrait (412 x 915) and
 * landscape (915 x 412): the Fund's Donate tab while funding and while building, the chief desk with its Projects
 * button and the project sheet, and the morning card after the road repair. The Village Hall from the real map.
 */
class TownProjectsScreenshotTest {
    private val out = File(designRepoRoot(), "docs/screenshots/CTL-933").apply { mkdirs() }

    private fun atlas(): Atlas {
        val dir = File(designRepoRoot(), "docs/design/atlas")
        val json = File(dir, "our-art-v32.json").readText()
        val image = Image.makeFromEncoded(File(dir, "our-art-v32.png").readBytes()).toComposeImageBitmap()
        return Atlas(image = image, sprites = Atlas.parse(json))
    }

    private fun GameState.human(): Player = players.first { it.human }

    /** Dry 10, 9:00, a worker with ₱4,250, 60 kg stone and 25 kg gravel; the waiting shed built, the road running. */
    private fun state(run: ProjectRun): GameState {
        val start = GameState.newSolo(seed = 1, role = Role.WORKER).copy(date = GameDate(10))
        val me = start.players.first { it.human }.id
        val neighbour = start.players.first { !it.human }.id
        return start.build(TownProject.WAITING_SHED).copy(
            townProject = run.copy(donors = mapOf(me to 1_200, neighbour to 3_000)),
            players = start.players.map {
                if (!it.human) {
                    it
                } else {
                    it.copy(
                        clock = Clock.at(9, 0),
                        cash = 4_250,
                        inventory = it.inventory.add(ItemIds.STONE, 60, GameDate(10))
                            .add(ItemIds.GRAVEL, 25, GameDate(10)),
                    )
                }
            },
        )
    }

    private val funding = ProjectRun(TownProject.QUARRY_ROAD, funded = 9_200, startedOn = 3)
    private val building = ProjectRun(TownProject.QUARRY_ROAD, 15_000, startedOn = 3, buildingFrom = 11, doneOn = 17)

    private fun hall(): TiledMap =
        TiledMap.parse("village-hall", File(designRepoRoot(), "docs/design/maps/village-hall.tmj").readText())

    private fun world(
        state: GameState,
        use: String,
        at: PixelPoint,
        configure: (WorldUiState) -> WorldUiState,
    ): WorldUiState {
        val human = state.human()
        val map = hall()
        val thing = map.interactables.first { it.kind == use }
        val verb = if (use == CHIEF_DESK) Verb.Pass else Verb.Fund
        val base = WorldUiState(
            loading = false,
            hud = HudUi(
                time = human.clock.toString(),
                afterMidnight = false,
                date = "Dry 10 · Wed",
                weather = WeatherIcon.Clear,
                cash = "₱4,250",
                stamina = human.stamina,
                maxStamina = 100,
            ),
            map = map,
            arrival = Arrival(map.id, at, serial = 1),
            inReach = InReach(verb, interactable = thing),
        )
        return configure(base)
    }

    private fun shot(name: String, ui: WorldUiState) {
        val atlas = atlas()
        for ((modeName, mode) in listOf("light" to ThemeMode.Light, "dusk" to ThemeMode.Dusk)) {
            for ((orient, size) in listOf("portrait" to (412 to 915), "landscape" to (915 to 412))) {
                val png = ImageComposeScene(width = size.first, height = size.second, density = Density(1f)) {
                    CompositionLocalProvider(LocalDesktopSheets provides false) {
                        CuteTownTheme(mode = mode) { WorldScreen(ui, onAction = {}, loadAtlas = { atlas }) }
                    }
                }.use {
                    it.render(0L)
                    it.render(600_000_000L)
                    it.render(1_200_000_000L).encodeToData(EncodedImageFormat.PNG)!!.bytes
                }
                val file = File(out, "$name-$modeName-$orient.png")
                file.writeBytes(png)
                assertTrue(file.length() > 0)
            }
        }
    }

    @Test
    fun rendersTheDonateTabWhileFunding() {
        val state = state(funding)
        val sheet = state.fundSheet(state.human(), FundTab.Donate, donateAmount = 1_000)
        assertEquals("₱9,200 of ₱15,000", sheet.donate.card?.progress)
        assertEquals("Donate · ₱1,000", sheet.donate.button)
        assertEquals("Give 60 kg stone · worth ₱300", sheet.donate.goods.first().label)
        shot(
            "donate-funding",
            world(state, FUND, PixelPoint(176, 64)) {
                it.copy(fund = sheet, orePlace = OrePlace.Fund)
            },
        )
    }

    @Test
    fun rendersTheDonateTabWhileBuilding() {
        val state = state(building)
        val sheet = state.fundSheet(state.human(), FundTab.Donate)
        assertEquals("Building · done Dry 17", sheet.donate.card?.progress)
        assertEquals("Fully funded", sheet.donate.why)
        shot(
            "donate-building",
            world(state, FUND, PixelPoint(176, 64)) {
                it.copy(fund = sheet, orePlace = OrePlace.Fund)
            },
        )
    }

    @Test
    fun rendersTheChiefDeskWithItsProjectsButton() {
        val state = state(funding)
        shot("chief-desk", world(state, CHIEF_DESK, PixelPoint(112, 80)) { it.copy(projectsButton = true) })
    }

    @Test
    fun rendersTheProjectSheet() {
        val state = state(funding)
        val sheet = state.projectSheet(state.human())
        assertEquals(2, sheet.donors.size)
        assertTrue(sheet.donors.any { it.you })
        assertEquals(listOf("Waiting shed"), sheet.built)
        shot(
            "project-sheet",
            world(state, CHIEF_DESK, PixelPoint(112, 80)) {
                it.copy(projects = sheet, projectsOpen = true)
            },
        )
    }

    @Test
    fun rendersTheMorningCardAfterTheRoad() {
        val state = state(funding).copy(townProject = null).build(TownProject.QUARRY_ROAD)
        val card = MorningCard(
            title = "Dry 18 · Thu",
            weather = WeatherIcon.Clear,
            weatherLine = "Clear: water your crops",
            today = listOf("Payday"),
        ).withProjectFinished(state, TownProject.QUARRY_ROAD)
        assertEquals("The road repair is finished. The jeep runs to the quarry now.", card.today.first())
        shot("morning-road", world(state, FUND, PixelPoint(176, 64)) { it.copy(morning = assertNotNull(card)) })
    }
}
