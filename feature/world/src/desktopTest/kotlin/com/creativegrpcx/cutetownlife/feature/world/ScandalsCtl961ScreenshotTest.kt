package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import com.creativegrpcx.cutetownlife.core.designsystem.LocalDesktopSheets
import com.creativegrpcx.cutetownlife.core.designsystem.Primitives
import com.creativegrpcx.cutetownlife.core.designsystem.SheetLayout
import com.creativegrpcx.cutetownlife.core.designsystem.ThemeMode
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.render.encodePng
import com.creativegrpcx.cutetownlife.core.sim.Evidence
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.HearingResult
import com.creativegrpcx.cutetownlife.core.sim.Holder
import com.creativegrpcx.cutetownlife.core.sim.Lead
import com.creativegrpcx.cutetownlife.core.sim.LeadKind
import com.creativegrpcx.cutetownlife.core.sim.NORA
import com.creativegrpcx.cutetownlife.core.sim.Office
import com.creativegrpcx.cutetownlife.core.sim.Page
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Politics
import com.creativegrpcx.cutetownlife.core.sim.ProjectRun
import com.creativegrpcx.cutetownlife.core.sim.Reporter
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Scandal
import com.creativegrpcx.cutetownlife.core.sim.Seat
import com.creativegrpcx.cutetownlife.core.sim.Story
import com.creativegrpcx.cutetownlife.core.sim.TownProject
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import java.io.File
import kotlin.test.Test
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image

/**
 * Renders scandals on screen (CTL-961, D-1404, D-1403) to docs/screenshots/CTL-961, Light and Dusk, portrait
 * (412 x 915) and landscape (915 x 412): the skim card and the desk's Project funds row, the Notebook's scandal lead,
 * the photo card's Use as evidence, the Village Daily's scandal stories, the hearing both ways and People's
 * "Won't run again". Placeholder art only: the characters are placeholders, the photo is drawn here.
 */
class ScandalsCtl961ScreenshotTest {
    private val out = File(designRepoRoot(), "docs/screenshots/CTL-961").apply { mkdirs() }

    private val atlas: Atlas by lazy {
        val dir = File(designRepoRoot(), "docs/design/atlas")
        val image = Image.makeFromEncoded(File(dir, "our-art-v32.png").readBytes()).toComposeImageBitmap()
        Atlas(image = image, sprites = Atlas.parse(File(dir, "our-art-v32.json").readText()))
    }

    private fun GameState.human(): Player = players.first { it.human }

    private fun GameState.with(change: (Player) -> Player, edit: (GameState) -> GameState = { it }): GameState =
        edit(copy(players = players.map { if (it.human) change(it) else it }))

    /** Day 40, 10:00: the human is Chief with a project building, politics Drama, a scandal lead in the notebook. */
    private fun state(): GameState {
        val start = GameState.newSolo(seed = 1, role = Role.WORKER).copy(date = GameDate(40), villageFund = 32_400)
        val me = start.human().id
        val lead = Lead(
            "lead-1",
            LeadKind.SCANDAL,
            "rosa",
            "joel",
            day = 38,
            expires = 52,
            evidence = setOf(Evidence.LEDGER),
            project = TownProject.COVERED_MARKET,
            pesos = 4_000,
        )
        return start.with(
            {
                it.copy(
                    clock = Clock.at(10, 0),
                    cash = 4_250,
                    reputation = 20,
                    office = Office(Seat.CHIEF, 112),
                    reporter = Reporter(credibility = 6, leads = listOf(lead), nextLead = 2),
                )
            },
        ) {
            it.copy(
                offices = it.offices.copy(chief = Holder.Player(me), caught = mapOf("ben" to 2)),
                townProject = ProjectRun(
                    TownProject.COVERED_MARKET,
                    funded = 40_000,
                    startedOn = 30,
                    buildingFrom = 41,
                    doneOn = 50,
                ),
                scandals = listOf(
                    Scandal(Holder.Player(me), TownProject.COVERED_MARKET, 4_000, 38, witness = "joel"),
                    Scandal(Holder.Villager("rosa"), TownProject.WAITING_SHED, 1_500, 37, witness = "carmen"),
                ),
                tunables = it.tunables.copy(drama = it.tunables.drama.copy(politics = Politics.DRAMA)),
            )
        }
    }

    private fun photoPng(): ByteArray {
        val bitmap = ImageBitmap(96, 72)
        val canvas = Canvas(bitmap)
        fun box(color: Color, l: Float, t: Float, r: Float, b: Float) =
            canvas.drawRect(l, t, r, b, Paint().apply { this.color = color })
        box(Color(0xFF9BD3F0), 0f, 0f, 96f, 40f)
        box(Color(0xFFB0A090), 20f, 12f, 76f, 56f)
        box(Color(0xFF7BBF5A), 0f, 56f, 96f, 72f)
        return encodePng(bitmap)!!
    }

    private fun shot(name: String, content: @Composable (SheetLayout) -> Unit) {
        for ((modeName, mode) in listOf("light" to ThemeMode.Light, "dusk" to ThemeMode.Dusk)) {
            for ((orient, size) in listOf("portrait" to (412 to 915), "landscape" to (915 to 412))) {
                val layout = if (orient == "portrait") SheetLayout.Bottom else SheetLayout.Side
                val png = ImageComposeScene(width = size.first, height = size.second, density = Density(1f)) {
                    CompositionLocalProvider(LocalDesktopSheets provides false) {
                        CuteTownTheme(mode = mode) {
                            Box(
                                Modifier.fillMaxSize().background(Primitives.Leaf500),
                                contentAlignment = Alignment.BottomCenter,
                            ) { content(layout) }
                        }
                    }
                }.use { scene ->
                    scene.render(0L)
                    scene.render(600_000_000L)
                    scene.render(1_200_000_000L).encodeToData(EncodedImageFormat.PNG)!!.bytes
                }
                val file = File(out, "$name-$modeName-$orient.png")
                file.writeBytes(png)
                assertTrue(file.length() > 0)
            }
        }
    }

    @Test
    fun deskWithProjectFunds() {
        val state = state()
        val desk = state.chiefDesk(state.human(), ChiefDeskView())
        assertTrue(desk.rows.any { it.page == DeskPage.Skim })
        shot("desk-project-funds") { layout -> ChiefDeskSheetView(desk, layout) {} }
    }

    @Test
    fun skimCard() {
        val state = state()
        val desk = state.chiefDesk(state.human(), ChiefDeskView(page = DeskPage.Skim))
        assertNotNull(desk.skim)
        shot("skim-card") { layout -> ChiefDeskSheetView(desk, layout) {} }
    }

    @Test
    fun notebookScandalLead() {
        val state = state()
        val open = assertNotNull(state.phoneNotebook(state.human(), NotebookTab.Open))
        assertNotNull(open.leads.single().note)
        shot("notebook-scandal") { layout -> PhoneNotebookSheetView(open, layout) {} }
    }

    @Test
    fun photoCardUseAsEvidence() {
        val card = savedCard("photo-1", photoPng(), evidence = "lead-1")
        shot("photo-use-as-evidence") { PhotoCardView(card, {}, Modifier.padding(8.dp)) }
    }

    @Test
    fun villageDailyPageOne() {
        val state = state()
        val me = state.human().id
        val withStories = state.copy(
            stories = listOf(
                Story(
                    40,
                    LeadKind.SCANDAL,
                    me,
                    me,
                    Page.ONE,
                    bold = true,
                    evidence = 3,
                    pesos = 4_000,
                    project = TownProject.COVERED_MARKET,
                ),
                Story(
                    40,
                    LeadKind.SCANDAL,
                    "rosa",
                    NORA,
                    Page.ONE,
                    evidence = 2,
                    pesos = 1_500,
                    project = TownProject.WAITING_SHED,
                ),
            ),
        )
        val paper = withStories.villageDaily()
        assertTrue(paper.stories.size == 2)
        shot("village-daily-scandal") { layout -> PhoneSheetView(PhoneSheet.Paper(paper), atlas, layout) {} }
    }

    private fun hearing(strong: Boolean, state: GameState) = HearingResult(
        official = Holder.Player(state.human().id),
        project = TownProject.COVERED_MARKET,
        pesos = 4_000,
        fine = if (strong) 2_000 else 0,
        strong = strong,
    )

    private fun hearingShot(name: String, strong: Boolean) {
        val state = state()
        val scene = assertNotNull(state.hearingSceneUi(state.human(), hearing(strong, state), serial = 1))
        shot(name) {
            val run = HeartSceneRun(scene.scene)
            repeat(scene.scene.opening.size) { run.advance() }
            assertIs<SceneShown.Beat>(run.shown)
            HeartSceneView(scene, atlas, emptyList(), {}, run = run)
        }
    }

    @Test
    fun hearingStrong() = hearingShot("hearing-strong", strong = true)

    @Test
    fun hearingFair() = hearingShot("hearing-fair", strong = false)

    @Test
    fun peopleWontRunAgain() {
        val state = state().with({ p ->
            p.copy(friendship = mapOf("ben" to com.creativegrpcx.cutetownlife.core.sim.Friendship(300, met = true)))
        })
        val people = state.phonePeople(state.human(), PeopleTab.All, open = "ben")
        assertNotNull(people.open?.caught)
        shot("people-wont-run-again") { layout -> PhoneSheetView(PhoneSheet.PeopleApp(people), atlas, layout) {} }
    }
}
