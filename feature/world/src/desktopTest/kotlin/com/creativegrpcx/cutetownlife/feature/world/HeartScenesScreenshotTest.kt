package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import com.creativegrpcx.cutetownlife.core.designsystem.Primitives
import com.creativegrpcx.cutetownlife.core.designsystem.SheetLayout
import com.creativegrpcx.cutetownlife.core.designsystem.ThemeMode
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.sim.Friendship
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Weather
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import com.creativegrpcx.cutetownlife.core.ui.villagerLines
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image

/**
 * Renders heart events (CTL-896, D-1302) to docs/screenshots/CTL-896: the talk box's offer, a scene's opening line,
 * its first beat with the two replies (at sunset), and Pilar's profile with the Heart events section; each in Light
 * and Dusk, phone portrait and landscape. No pack art: characters are placeholders; the emotes and the heart come from
 * our own art sheet (v24, in git).
 */
class HeartScenesScreenshotTest {
    private val out = File(System.getProperty("screenshotsOut") ?: "build/screenshots", "CTL-896").apply { mkdirs() }
    private val docs = File(System.getProperty("screenshotsOut") ?: "../../docs/screenshots").parentFile

    private val atlas: Atlas by lazy {
        val dir = File(docs, "design/atlas")
        val image = Image.makeFromEncoded(File(dir, "our-art-v24.png").readBytes()).toComposeImageBitmap()
        val sprites = Atlas.parse(File(dir, "our-art-v24.json").readText())
            .filterKeys { it.startsWith("Emote/") || it.startsWith("Mark/") || it == "Icon/Heart" }
        Atlas(image = image, sprites = sprites)
    }

    /** Dry 3 at [clock], clear, Pilar at [points] with [seen] heart events seen. */
    private fun world(
        points: Int,
        seen: Set<Int> = emptySet(),
        clock: Clock = Clock.at(8, 0),
    ): Pair<GameState, Player> {
        val solo = GameState.newSolo(seed = 1, role = Role.FARMER)
        val today = solo.date.day
        val friend = Friendship(points = points, met = true, talkedOn = today, heartEventsSeen = seen)
        val state = solo.copy(
            weather = Weather.CLEAR,
            storms = emptyList(),
            players = solo.players.map {
                if (it.human) it.copy(clock = clock, friendship = mapOf("pilar" to friend)) else it
            },
        )
        return state to state.players.first { it.human }
    }

    private fun shot(
        name: String,
        mode: ThemeMode,
        portrait: Boolean,
        tall: Boolean,
        content: @Composable (SheetLayout) -> Unit,
    ) {
        val (width, height) = if (portrait) 412 to (if (tall) 1500 else 915) else 915 to (if (tall) 1100 else 412)
        val size = if (portrait) "portrait" else "landscape"
        val png = ImageComposeScene(width = width, height = height, density = Density(1f)) {
            CuteTownTheme(mode = mode) {
                Box(Modifier.fillMaxSize().background(Primitives.Leaf500), contentAlignment = Alignment.BottomCenter) {
                    content(if (portrait) SheetLayout.Bottom else SheetLayout.Side)
                }
            }
        }.use { it.render(0L).encodeToData(EncodedImageFormat.PNG)!!.bytes }
        val file = File(out, "$name-${if (mode == ThemeMode.Light) "light" else "dusk"}-$size.png")
        file.writeBytes(png)
        assertTrue(file.length() > 0)
    }

    private fun eachMode(name: String, tall: Boolean = false, content: @Composable (SheetLayout) -> Unit) {
        for (mode in listOf(ThemeMode.Light, ThemeMode.Dusk)) {
            for (portrait in listOf(true, false)) shot(name, mode, portrait, tall, content)
        }
    }

    @Test
    fun talkOffer() {
        val (state, player) = world(points = 200)
        val offer = assertNotNull(state.heartOffer(player, "pilar"))
        assertEquals("Grandma Pilar looks like she wants to talk.", offer.line)
        val talk = TalkUi(
            villagerId = "pilar",
            name = "Grandma Pilar",
            role = "Chapel caretaker",
            look = "pilar",
            counter = null,
            hearts = "2 of 10",
            heartProgress = 0.0f,
            line = villagerLines("pilar")!!.clear,
            gift = true,
            shop = null,
            heart = offer,
        )
        eachMode("talk-offer") { TalkBox(talk, atlas, {}, Modifier.padding(8.dp)) }
    }

    @Test
    fun sceneLine() {
        val (state, player) = world(points = 200)
        val scene = assertNotNull(state.heartSceneUi(player, "pilar", serial = 1))
        eachMode("scene-line") { HeartSceneView(scene, atlas, emptyList(), {}) }
    }

    @Test
    fun sceneBeat() {
        val (state, player) = world(points = 200)
        val scene = assertNotNull(state.heartSceneUi(player, "pilar", serial = 1)).copy(tint = SceneTint.Sunset)
        eachMode("scene-beat") {
            val run = HeartSceneRun(scene.scene)
            repeat(scene.scene.opening.size) { run.advance() }
            assertIs<SceneShown.Beat>(run.shown)
            HeartSceneView(scene, atlas, emptyList(), {}, run = run)
        }
    }

    @Test
    fun profile() {
        val (state, player) = world(points = 450, seen = setOf(2))
        val people = state.phonePeople(player, PeopleTab.All, open = "pilar")
        val rows = assertNotNull(people.open).heartEvents
        assertEquals(listOf("Seen", "Next"), rows.take(2).map { it.status })
        eachMode("profile", tall = true) { PhoneSheetView(PhoneSheet.PeopleApp(people), atlas, it) {} }
    }
}
