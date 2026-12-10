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
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.sim.Engagement
import com.creativegrpcx.cutetownlife.core.sim.Friendship
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Partner
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.RingTier
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Skill
import com.creativegrpcx.cutetownlife.core.sim.Weather
import com.creativegrpcx.cutetownlife.core.sim.WeddingPlace
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import com.creativegrpcx.cutetownlife.core.sim.weddingGuests
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image

/**
 * Renders proposing and the wedding on screen (CTL-904, D-1303) to docs/screenshots/CTL-904: the forge's Jewelry tab
 * with the ring and bands rows (and the bands ordered), the propose card, the proposal scene's beat, the wedding sheet,
 * a wedding scene beat with 24 guests and Pilar officiating, the Calendar with the wedding day, and the partner's People
 * profile with Break up; each in Light and Dusk, phone portrait and landscape. No pack art: characters are
 * placeholders; the emotes, the heart, the rings and the bands come from our own art sheet (v27, in git).
 */
class WeddingScreenshotTest {
    private val out = File(System.getProperty("screenshotsOut") ?: "build/screenshots", "CTL-904").apply { mkdirs() }
    private val docs = File(System.getProperty("screenshotsOut") ?: "../../docs/screenshots").parentFile

    private val atlas: Atlas by lazy {
        val dir = File(docs, "design/atlas")
        val image = Image.makeFromEncoded(File(dir, "our-art-v27.png").readBytes()).toComposeImageBitmap()
        val sprites = Atlas.parse(File(dir, "our-art-v27.json").readText())
            .filterKeys {
                it.startsWith("Emote/") || it.startsWith("Mark/") || it == "Icon/Heart" || it == BRACELET_SPRITE ||
                    it == SIMPLE_RING_SPRITE || it == FINE_RING_SPRITE || it == BANDS_SPRITE
            }
        Atlas(image = image, sprites = sprites)
    }

    /** Rainy 2 (day 30), clear, at [clock]; Ivy at 10 hearts, the partner; [engaged] when given; the bands in the bag. */
    private fun world(
        clock: Clock = Clock.at(10, 0),
        today: Int = 30,
        engaged: Engagement? = null,
        ring: String? = null,
        bands: Boolean = false,
        mining: Boolean = true,
        extra: (Player) -> Player = { it },
    ): Pair<GameState, Player> {
        val solo = GameState.newSolo(seed = 1, role = Role.FARMER)
        val date = GameDate(today)
        val state = solo.copy(
            date = date,
            weather = Weather.CLEAR,
            storms = emptyList(),
            players = solo.players.map {
                if (!it.human) return@map it
                var player = it.copy(
                    clock = clock,
                    cash = 12_000,
                    friendship = mapOf(
                        "ivy" to Friendship(points = 1_000, met = true, talkedOn = date.day),
                        "pilar" to Friendship(points = 300, met = true),
                    ),
                    partner = Partner("ivy", since = GameDate(10), lastDate = GameDate(20)).takeIf { engaged == null },
                    engaged = engaged,
                )
                if (mining) player = player.copy(skillMilliXp = player.skillMilliXp + (Skill.MINING to 4_000_000L))
                var bag = player.inventory
                if (ring != null) bag = bag.add(ring, 1, date)
                if (bands) bag = bag.add(ItemIds.WEDDING_BANDS, 1, date)
                player = player.copy(inventory = bag)
                extra(player)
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
        val (state, player) = world(ring = null) {
            val bag = it.inventory.add(ItemIds.SILVER_BAR, 3, GameDate(30)).add(ItemIds.AMETHYST, 2, GameDate(30))
            it.copy(inventory = bag)
        }
        val sheet = state.smeltSheet(player, ForgeTab.Jewelry)
        val rows = assertNotNull(sheet.jewelry).rows
        assertEquals(JewelryItem.entries.toSet(), rows.map { it.item }.toSet())
        val off = rows.filter { !it.button.enabled }.joinToString { "${it.title}: ${it.button.why}" }
        assertTrue(rows.all { it.button.enabled }, off)
        assertTrue(rows.any { it.title.startsWith("Fine ring") })
        eachMode("forge-jewelry", tall = true) { SmeltSheetView(sheet, atlas) {} }
    }

    @Test
    fun forgeJewelryOrdered() {
        val (state, player) = world { it.copy(bandsOrder = 30) }
        val rows = assertNotNull(state.smeltSheet(player, ForgeTab.Jewelry).jewelry).rows
        val order = rows.first { it.item == JewelryItem.OrderBands }
        assertEquals(BANDS_ORDERED, order.button.why)
        shot("forge-jewelry-ordered", ThemeMode.Light, portrait = true, tall = true) {
            SmeltSheetView(state.smeltSheet(player, ForgeTab.Jewelry), atlas) {}
        }
    }

    @Test
    fun proposeCard() {
        val (state, player) = world(ring = ItemIds.SIMPLE_RING)
        assertTrue(state.proposes(player, "ivy", ItemIds.SIMPLE_RING))
        val propose = assertNotNull(state.proposeUi("ivy"))
        assertEquals("Propose to Ivy?", propose.title)
        val talk = assertNotNull(state.talkUi(player, "ivy", counter = null, reaction = null))
        eachMode("propose-card") {
            TalkBox(talk, atlas, {}, Modifier.padding(8.dp))
            ProposeDialog(propose) {}
        }
    }

    @Test
    fun proposalScene() {
        val (state, player) = world(ring = ItemIds.SIMPLE_RING)
        val scene = assertNotNull(state.proposalSceneUi(player, "ivy", RingTier.SIMPLE, serial = 1))
        assertEquals(RingTier.SIMPLE, scene.proposal)
        eachMode("proposal-scene") {
            val run = HeartSceneRun(scene.scene)
            repeat(scene.scene.opening.size) { run.advance() }
            assertIs<SceneShown.Beat>(run.shown)
            HeartSceneView(scene, atlas, emptyList(), {}, run = run)
        }
    }

    @Test
    fun weddingSheet() {
        // Rainy 2: the earliest day is Rainy 9, Rainy 18 is a festival; Rainy 20 is picked at the plaza.
        val (state, player) = world(
            engaged = Engagement("ivy", RingTier.FINE, since = GameDate(25)),
            bands = true,
        )
        val visit = WeddingVisit(WeddingPlace.PLAZA, page = 0, selected = 28 + 20, tapped = 28 + 18)
        val sheet = assertNotNull(state.weddingSheet(player, visit))
        assertEquals("Your wedding with Ivy", sheet.title)
        assertEquals(BANDS_IN_BAG, sheet.bands)
        assertEquals(null, sheet.blocked)
        assertTrue(sheet.days.any { !it.allowed }, "some days are disallowed")
        assertTrue(sheet.note.orEmpty().startsWith("Festival"), sheet.note)
        eachMode("wedding-sheet") { WeddingSheetView(sheet, atlas, {}, layout = it) }
    }

    @Test
    fun weddingScene() {
        val (state, player) = world(
            engaged = Engagement(
                "ivy",
                RingTier.FINE,
                since = GameDate(25),
                day = GameDate(30),
                place = WeddingPlace.PLAZA,
            ),
            bands = true,
        )
        val base = assertNotNull(state.weddingSceneUi(player, map = null, grid = null, tile = null, serial = 1))
        val guests = weddingGuestLooks("ivy", state.tunables.relationships.weddingGuests(RingTier.FINE))
            .mapIndexed { i, look -> WeddingGuestUi(look, Tile(i % 8, i / 8)) }
        assertEquals(24, guests.size)
        val scene = base.copy(guests = guests)
        eachMode("wedding-scene") {
            val run = HeartSceneRun(scene.scene)
            var steps = 0
            while (run.shown !is SceneShown.Beat && steps++ < 20) run.advance()
            val beat = assertIs<SceneShown.Beat>(run.shown)
            assertTrue(beat.toString().contains("Put on the band"), beat.toString())
            HeartSceneView(scene, atlas, emptyList(), {}, run = run)
        }
    }

    @Test
    fun calendarWedding() {
        val (state, player) = world(
            engaged = Engagement(
                "ivy",
                RingTier.FINE,
                since = GameDate(25),
                day = GameDate(48),
                place = WeddingPlace.PLAZA,
            ),
            bands = true,
        )
        val calendar = state.phoneCalendar(player, page = 0, selected = 48)
        val detail = assertNotNull(calendar.detail)
        assertTrue(detail.entries.any { it.title == "Your wedding with Ivy · 10:00, plaza" }, detail.entries.toString())
        eachMode("calendar-wedding", tall = true) { PhoneSheetView(PhoneSheet.CalendarApp(calendar), atlas, it) {} }
    }

    @Test
    fun peopleProfileBreakUp() {
        val (state, player) = world()
        val people = state.phonePeople(player, PeopleTab.All, open = "ivy")
        assertEquals(BREAK_UP, assertNotNull(people.open).breakUp)
        shot("people-profile-breakup", ThemeMode.Light, portrait = true, tall = true) {
            PhoneSheetView(PhoneSheet.PeopleApp(people), atlas, it) {}
        }
    }
}
