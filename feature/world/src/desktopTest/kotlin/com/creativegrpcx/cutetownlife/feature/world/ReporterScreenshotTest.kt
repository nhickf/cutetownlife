package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import com.creativegrpcx.cutetownlife.core.designsystem.Primitives
import com.creativegrpcx.cutetownlife.core.designsystem.SheetLayout
import com.creativegrpcx.cutetownlife.core.designsystem.ThemeMode
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.sim.Evidence
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Lead
import com.creativegrpcx.cutetownlife.core.sim.LeadKind
import com.creativegrpcx.cutetownlife.core.sim.NORA
import com.creativegrpcx.cutetownlife.core.sim.Page
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Reporter
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Story
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import java.io.File
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat

/**
 * Renders the reporter on screen (CTL-943) to docs/screenshots/CTL-943, Light and Dusk, portrait (412 x 915) and
 * landscape (915 x 412): Nora's pitch, the story builder (a bold headline chosen), Note it in a witness's box, the
 * Notebook (Open and Published) and the Village Daily with a page-one and an inside story. Placeholder art only.
 */
class ReporterScreenshotTest {
    private val out = File(designRepoRoot(), "docs/screenshots/CTL-943").apply { mkdirs() }

    private fun GameState.human(): Player = players.first { it.human }

    /** Dry 12 (day 12), 10:00: the human with [reporter] (null: no job) and the paper's [stories]. */
    private fun state(reporter: Reporter?, stories: List<Story> = emptyList()): GameState {
        val start = GameState.newSolo(seed = 1, role = Role.FARMER).copy(date = GameDate(12))
        return start.copy(
            players = start.players.map {
                if (it.human) it.copy(clock = Clock.at(10, 0), reporter = reporter) else it
            },
            stories = stories,
        )
    }

    private fun leads(me: String) = listOf(
        Lead("lead-1", LeadKind.PROJECT_FINISHED, "QUARRY_ROAD", "rosa", day = 11, expires = 14),
        Lead(
            "lead-2",
            LeadKind.RECORD_HARVEST,
            me,
            "pilar",
            day = 11,
            expires = 13,
            evidence = setOf(Evidence.WITNESS),
        ),
        Lead("lead-3", LeadKind.WEDDING, me, "pilar", day = 12, expires = 12),
    )

    private fun reporterState(): GameState {
        val base = state(null)
        return state(Reporter(credibility = 6, leads = leads(base.human().id), nextLead = 4))
    }

    private fun shot(name: String, content: @Composable (Boolean) -> Unit) {
        for ((modeName, mode) in listOf("light" to ThemeMode.Light, "dusk" to ThemeMode.Dusk)) {
            for ((orient, size) in listOf("portrait" to (412 to 915), "landscape" to (915 to 412))) {
                val portrait = orient == "portrait"
                val png = ImageComposeScene(width = size.first, height = size.second, density = Density(1f)) {
                    CuteTownTheme(mode = mode) { content(portrait) }
                }.use { it.render(0L).encodeToData(EncodedImageFormat.PNG)!!.bytes }
                val file = File(out, "$name-$modeName-$orient.png")
                file.writeBytes(png)
                assertTrue(file.length() > 0)
            }
        }
    }

    @Composable
    private fun Backdrop(content: @Composable BoxScope.() -> Unit) {
        Box(Modifier.fillMaxSize().background(Primitives.Leaf500), contentAlignment = Alignment.BottomCenter) {
            content()
        }
    }

    private fun layout(portrait: Boolean) = if (portrait) SheetLayout.Bottom else SheetLayout.Side

    @Test
    fun noraPitch() {
        val state = state(null)
        val talk = assertNotNull(state.talkUi(state.human(), NORA, null, null, pitching = true))
        assertNotNull(talk.pitch)
        shot("nora-pitch") { Backdrop { TalkBox(talk, Atlas.Placeholder, {}, Modifier.padding(8.dp)) } }
    }

    @Test
    fun storyBuilder() {
        val state = reporterState()
        val builder = assertNotNull(state.storyBuilder(state.human(), StoryVisit(selected = "lead-2", bold = true)))
        shot("story-builder") { portrait -> Backdrop { StoryBuilderSheetView(builder, {}, layout(portrait)) } }
    }

    @Test
    fun noteIt() {
        val state = reporterState()
        val talk = assertNotNull(state.talkUi(state.human(), "rosa", null, null))
        assertNotNull(talk.noteIt)
        shot("note-it") { Backdrop { TalkBox(talk, Atlas.Placeholder, {}, Modifier.padding(8.dp)) } }
    }

    @Test
    fun notebook() {
        val state = reporterState()
        val open = assertNotNull(state.phoneNotebook(state.human(), NotebookTab.Open))
        shot("notebook") { portrait -> Backdrop { PhoneNotebookSheetView(open, layout(portrait)) {} } }
    }

    @Test
    fun notebookPublished() {
        val base = reporterState()
        val me = base.human().id
        val done = Reporter(
            credibility = 6,
            leads = leads(me).map { if (it.id == "lead-2") it.copy(done = true) else it },
            nextLead = 4,
        )
        val state = state(
            done,
            listOf(
                Story(
                    11,
                    LeadKind.PROJECT_FINISHED,
                    "QUARRY_ROAD",
                    me,
                    Page.ONE,
                    bold = true,
                    evidence = 2,
                    pesos = 840,
                ),
                Story(9, LeadKind.RECORD_HARVEST, me, me, Page.INSIDE, evidence = 1, pesos = 310),
            ),
        )
        val published = assertNotNull(state.phoneNotebook(state.human(), NotebookTab.Published))
        shot("notebook-published") { portrait -> Backdrop { PhoneNotebookSheetView(published, layout(portrait)) {} } }
    }

    @Test
    fun pageOne() {
        val base = reporterState()
        val me = base.human().id
        val state = base.copy(
            stories = listOf(
                Story(12, LeadKind.PROJECT_FINISHED, "QUARRY_ROAD", me, Page.ONE, bold = true, evidence = 2),
                Story(12, LeadKind.RECORD_HARVEST, me, me, Page.INSIDE, evidence = 1),
            ),
        )
        val paper = state.villageDaily()
        assertTrue(paper.stories.size == 2)
        shot("page-one") { portrait ->
            Backdrop { PhoneSheetView(PhoneSheet.Paper(paper), layout = layout(portrait)) {} }
        }
    }
}
