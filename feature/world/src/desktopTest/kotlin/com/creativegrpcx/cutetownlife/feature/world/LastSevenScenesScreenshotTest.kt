package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import com.creativegrpcx.cutetownlife.core.designsystem.Primitives
import com.creativegrpcx.cutetownlife.core.designsystem.ThemeMode
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Pronoun
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.sim.Child
import com.creativegrpcx.cutetownlife.core.sim.Family
import com.creativegrpcx.cutetownlife.core.sim.Friendship
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Weather
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image

/**
 * Renders the last seven's heart scenes (CTL-923) to docs/screenshots/CTL-923: Rosa's first scene by day (Light) and
 * Tomas's 10 hearts scene on the bridge at night (the Dusk tint, Dusk mode), each at its first beat, phone portrait and
 * landscape. Characters are placeholders (no pack art); emotes from our own art sheet (v24, in git).
 */
class LastSevenScenesScreenshotTest {
    private val out = File(System.getProperty("screenshotsOut") ?: "build/screenshots", "CTL-923").apply { mkdirs() }
    private val docs = File(System.getProperty("screenshotsOut") ?: "../../docs/screenshots").parentFile

    private val atlas: Atlas by lazy {
        val dir = File(docs, "design/atlas")
        val image = Image.makeFromEncoded(File(dir, "our-art-v24.png").readBytes()).toComposeImageBitmap()
        val sprites = Atlas.parse(File(dir, "our-art-v24.json").readText())
            .filterKeys { it.startsWith("Emote/") || it.startsWith("Mark/") || it == "Icon/Heart" }
        Atlas(image = image, sprites = sprites)
    }

    /** Dry 3 at [clock], clear, [villager] at [points] with [seen] heart events seen; [family] for the player. */
    private fun world(
        villager: String,
        points: Int,
        seen: Set<Int>,
        clock: Clock,
        family: Family = Family(),
    ): Pair<GameState, Player> {
        val solo = GameState.newSolo(seed = 1, role = Role.FARMER)
        val today = solo.date.day
        val friend = Friendship(points = points, met = true, talkedOn = today, heartEventsSeen = seen)
        val state = solo.copy(
            weather = Weather.CLEAR,
            storms = emptyList(),
            players = solo.players.map {
                if (it.human) it.copy(clock = clock, friendship = mapOf(villager to friend), family = family) else it
            },
        )
        return state to state.players.first { it.human }
    }

    private fun shot(name: String, mode: ThemeMode, scene: HeartSceneUi) {
        for (portrait in listOf(true, false)) {
            val (width, height) = if (portrait) 412 to 915 else 915 to 412
            val png = ImageComposeScene(width = width, height = height, density = Density(1f)) {
                CuteTownTheme(mode = mode) {
                    Box(Modifier.fillMaxSize().background(Primitives.Leaf500), contentAlignment = Alignment.Center) {
                        val run = HeartSceneRun(scene.scene)
                        repeat(scene.scene.opening.size) { run.advance() }
                        assertIs<SceneShown.Beat>(run.shown)
                        HeartSceneView(scene, atlas, emptyList(), {}, run = run)
                    }
                }
            }.use { it.render(0L).encodeToData(EncodedImageFormat.PNG)!!.bytes }
            val file = File(out, "$name-${if (portrait) "portrait" else "landscape"}.png")
            file.writeBytes(png)
            assertTrue(file.length() > 0)
        }
    }

    @Test
    fun rosaByDay() {
        val (state, player) = world("rosa", points = 200, seen = emptySet(), clock = Clock.at(10, 0))
        val scene = assertNotNull(state.heartSceneUi(player, "rosa", serial = 1))
        assertEquals(SceneTint.Day, scene.tint)
        assertEquals(2, scene.threshold)
        shot("rosa-day-light", ThemeMode.Light, scene)
    }

    @Test
    fun tomasAtNightOnTheBridge() {
        val (state, player) = world("tomas", points = 1_000, seen = setOf(2, 4, 6, 8), clock = Clock.at(22, 0))
        val scene = assertNotNull(state.heartSceneUi(player, "tomas", serial = 1))
        assertEquals(SceneTint.Dusk, scene.tint)
        assertEquals(10, scene.threshold)
        assertTrue(scene.scene.setting.startsWith("The bridge at night"))
        shot("tomas-dusk", ThemeMode.Dusk, scene)
    }

    @Test
    fun joysSceneNamesThePlayersChildOnlyWithOne() {
        val child = Child("child-1", "Luz", Pronoun.SHE, GameDate(1), adopted = false, ageAtArrival = 0)
        val seen = setOf(2, 4)
        val (plain, alone) = world("joy", points = 600, seen = seen, clock = Clock.at(10, 0))
        val (parent, withChild) =
            world("joy", points = 600, seen = seen, clock = Clock.at(10, 0), family = Family(listOf(child)))
        val without = assertNotNull(plain.heartSceneUi(alone, "joy", serial = 1)).scene
        val withKid = assertNotNull(parent.heartSceneUi(withChild, "joy", serial = 1)).scene
        assertTrue(without.opening.none { "your little one" in it.text })
        assertTrue(withKid.opening.any { "your little one" in it.text })
    }
}
