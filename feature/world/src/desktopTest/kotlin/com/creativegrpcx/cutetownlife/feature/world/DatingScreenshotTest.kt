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
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.sim.DatePlace
import com.creativegrpcx.cutetownlife.core.sim.Friendship
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Partner
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Skill
import com.creativegrpcx.cutetownlife.core.sim.Weather
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image

/**
 * Renders dating on screen (CTL-900, D-1302) to docs/screenshots/CTL-900: the forge's Jewelry tab (Buy and Make
 * enabled; and Make disabled, "Mining 2"), the ask card over the talk box, the date sheet ("Meet at 18:00"), a date's
 * first beat at sunset, the partner's People profile and list, and the partner's talk box with its Date button; each in
 * Light and Dusk, phone portrait and landscape. No pack art: characters are placeholders; the emotes, the heart and the
 * bracelet come from our own art sheet (v26, in git).
 */
class DatingScreenshotTest {
    private val out = File(System.getProperty("screenshotsOut") ?: "build/screenshots", "CTL-900").apply { mkdirs() }
    private val docs = File(System.getProperty("screenshotsOut") ?: "../../docs/screenshots").parentFile

    private val atlas: Atlas by lazy {
        val dir = File(docs, "design/atlas")
        val image = Image.makeFromEncoded(File(dir, "our-art-v26.png").readBytes()).toComposeImageBitmap()
        val sprites = Atlas.parse(File(dir, "our-art-v26.json").readText())
            .filterKeys {
                it.startsWith("Emote/") || it.startsWith("Mark/") || it == "Icon/Heart" || it == BRACELET_SPRITE
            }
        Atlas(image = image, sprites = sprites)
    }

    /** Year 1, 41st day, clear, at [clock]; Ivy at 9 hearts; she is the partner when [dating]. */
    private fun world(
        clock: Clock = Clock.at(16, 0),
        dating: Boolean = true,
        mining: Boolean = true,
        quartz: Boolean = true,
    ): Pair<GameState, Player> {
        val solo = GameState.newSolo(seed = 1, role = Role.FARMER)
        val today = GameDate(41)
        val state = solo.copy(
            date = today,
            weather = Weather.CLEAR,
            storms = emptyList(),
            players = solo.players.map {
                if (!it.human) return@map it
                var player = it.copy(
                    clock = clock,
                    cash = 3_000,
                    friendship = mapOf(
                        "ivy" to Friendship(points = 920, met = true, talkedOn = today.day),
                        "pilar" to Friendship(points = 300, met = true),
                    ),
                    partner = Partner("ivy", since = GameDate(32), lastDate = GameDate(38)).takeIf { dating },
                )
                if (mining) player = player.copy(skillMilliXp = player.skillMilliXp + (Skill.MINING to 100_000L))
                if (quartz) player = player.copy(inventory = player.inventory.add(ItemIds.QUARTZ, 2, today))
                player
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
    fun forgeJewelry() {
        val (state, player) = world(clock = Clock.at(10, 0))
        val sheet = state.smeltSheet(player, ForgeTab.Jewelry)
        val jewelry = assertNotNull(sheet.jewelry)
        assertTrue(jewelry.buy.enabled)
        assertTrue(jewelry.make.enabled)
        eachMode("forge-jewelry") { SmeltSheetView(sheet, atlas) {} }
    }

    @Test
    fun forgeJewelryMakeDisabled() {
        val (state, player) = world(clock = Clock.at(10, 0), mining = false)
        val sheet = state.smeltSheet(player, ForgeTab.Jewelry)
        assertEquals("Mining 2", sheet.jewelry?.make?.why)
        shot("forge-jewelry-mining-2", ThemeMode.Light, portrait = true, tall = false) {
            SmeltSheetView(sheet, atlas) {}
        }
    }

    @Test
    fun askCard() {
        val (state, player) = world(dating = false)
        val ask = assertNotNull(state.askOutUi("ivy"))
        val talk = assertNotNull(state.talkUi(player, "ivy", counter = null, reaction = null))
        assertNull(talk.date)
        eachMode("ask-card") {
            TalkBox(talk, atlas, {}, Modifier.padding(8.dp))
            AskOutDialog(ask) {}
        }
    }

    @Test
    fun dateSheet() {
        val (state, player) = world()
        val sheet = assertNotNull(state.dateSheet(player, "ivy", DatePlace.RIVERSIDE_SUNSET))
        assertEquals("Meet at 18:00", sheet.meet)
        eachMode("date-sheet") { DateSheetView(sheet, {}, it) }
    }

    @Test
    fun dateBeat() {
        val (state, player) = world(clock = Clock.at(18, 0))
        val scene = assertNotNull(state.dateSceneUi(player, "ivy", DatePlace.RIVERSIDE_SUNSET, serial = 1))
        assertEquals(SceneTint.Sunset, scene.tint)
        eachMode("date-beat") {
            val run = HeartSceneRun(scene.scene)
            repeat(scene.scene.opening.size) { run.advance() }
            assertIs<SceneShown.Beat>(run.shown)
            HeartSceneView(scene, atlas, emptyList(), {}, run = run)
        }
    }

    @Test
    fun partnerProfile() {
        val (state, player) = world()
        val people = state.phonePeople(player, PeopleTab.All, open = "ivy")
        val lines = assertNotNull(people.open).datingLines
        assertTrue(lines.isNotEmpty())
        eachMode("people-profile", tall = true) { PhoneSheetView(PhoneSheet.PeopleApp(people), atlas, it) {} }
    }

    @Test
    fun peopleListPartnerFirst() {
        val (state, player) = world()
        val people = state.phonePeople(player, PeopleTab.All, open = null)
        assertEquals("ivy", people.rows.first().villagerId)
        eachMode("people-list") { PhoneSheetView(PhoneSheet.PeopleApp(people), atlas, it) {} }
    }

    @Test
    fun partnerTalkBox() {
        val (state, player) = world()
        val talk = assertNotNull(state.talkUi(player, "ivy", counter = null, reaction = null))
        assertTrue(talk.dating)
        assertEquals("Date", talk.date)
        eachMode("talk-partner") { TalkBox(talk, atlas, {}, Modifier.padding(8.dp)) }
    }
}
