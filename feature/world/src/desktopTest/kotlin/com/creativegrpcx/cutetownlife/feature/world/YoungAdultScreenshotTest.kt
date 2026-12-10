package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import com.creativegrpcx.cutetownlife.core.designsystem.LocalDesktopSheets
import com.creativegrpcx.cutetownlife.core.designsystem.Primitives
import com.creativegrpcx.cutetownlife.core.designsystem.SheetLayout
import com.creativegrpcx.cutetownlife.core.designsystem.ThemeMode
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.FurnitureKind
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Pronoun
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.render.CollisionGrid
import com.creativegrpcx.cutetownlife.core.render.PixelPoint
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import com.creativegrpcx.cutetownlife.core.sim.Child
import com.creativegrpcx.cutetownlife.core.sim.Chore
import com.creativegrpcx.cutetownlife.core.sim.Family
import com.creativegrpcx.cutetownlife.core.sim.Friendship
import com.creativegrpcx.cutetownlife.core.sim.Future
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Notice
import com.creativegrpcx.cutetownlife.core.sim.NoticeFrom
import com.creativegrpcx.cutetownlife.core.sim.NoticeKind
import com.creativegrpcx.cutetownlife.core.sim.Pet
import com.creativegrpcx.cutetownlife.core.sim.PetKind
import com.creativegrpcx.cutetownlife.core.sim.Placement
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Plot
import com.creativegrpcx.cutetownlife.core.sim.RingTier
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Skill
import com.creativegrpcx.cutetownlife.core.sim.Spouse
import com.creativegrpcx.cutetownlife.core.sim.Weather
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
 * Renders the young adult's choice (CTL-972) to docs/screenshots/CTL-972, Light and Dusk, portrait (412 x 915) and
 * landscape (915 x 412): the choice card and its own-life confirm over the village, a helper's talk box and chore
 * sheet, the People app with a moved-out child (list and profile) and the Family thread in Messages.
 */
class YoungAdultScreenshotTest {
    private val out = File(designRepoRoot(), "docs/screenshots/CTL-972").apply { mkdirs() }

    private val atlas: Atlas by lazy {
        val dir = File(designRepoRoot(), "docs/design/atlas")
        val image = Image.makeFromEncoded(File(dir, "our-art-v29.png").readBytes()).toComposeImageBitmap()
        Atlas(image = image, sprites = Atlas.parse(File(dir, "our-art-v29.json").readText()))
    }

    private fun map(id: String) =
        TiledMap.parse(id, File(designRepoRoot(), "docs/design/maps/$id.tmj").readText()).withFestival(null)

    private val luz = Child("child-1", "Luz", Pronoun.SHE, GameDate(38), true, 2)

    private fun world(day: Int, kid: Child, inbox: List<Notice> = emptyList()): Pair<GameState, Player> {
        val solo = GameState.newSolo(seed = 1, role = Role.FARMER)
        val state = solo.copy(date = GameDate(day), weather = Weather.CLEAR, storms = emptyList())
        val human = state.players.first { it.human }.let { me ->
            me.copy(
                clock = Clock.at(8, 0),
                cash = 12_480,
                strayAnswered = true,
                inbox = inbox,
                spouse = Spouse("ivy", since = GameDate(5), RingTier.SIMPLE, movedIn = true),
                family = Family(listOf(kid), me.family.expecting),
                plots = me.plots.mapIndexed { i, plot ->
                    if (i < 4) Plot.Growing(ItemIds.TOMATO, 2, false, 10, 20, 0) else plot
                },
                friendship = mapOf(
                    "ivy" to Friendship(points = 1_000, met = true, married = true),
                    kid.id to Friendship(points = 400, met = true),
                ),
            )
        }
        return state.copy(players = state.players.map { if (it.id == human.id) human else it }) to human
    }

    private fun hud(player: Player) = HudUi(
        time = "8:00",
        afterMidnight = false,
        date = "Dry 12 · Fri",
        weather = WeatherIcon.Clear,
        cash = "₱${player.cash}",
        stamina = player.stamina,
        maxStamina = 100,
    )

    private fun village() = map("village-v1").let {
        WorldUiState(
            loading = false,
            map = it,
            arrival = Arrival(it.id, it.spawns.getValue("player-start"), serial = 1),
        )
    }

    private fun render(mode: ThemeMode, portrait: Boolean, name: String, content: @Composable (Boolean) -> Unit) {
        val (w, h) = if (portrait) 412 to 915 else 915 to 412
        val png = ImageComposeScene(width = w, height = h, density = Density(1f)) {
            CompositionLocalProvider(LocalDesktopSheets provides false) {
                CuteTownTheme(mode = mode) { content(portrait) }
            }
        }.use {
            it.render(0L)
            it.render(600_000_000L)
            it.render(1_200_000_000L).encodeToData(EncodedImageFormat.PNG)!!.bytes
        }
        val modeName = if (mode == ThemeMode.Light) "light" else "dusk"
        val file = File(out, "$name-$modeName-${if (portrait) "portrait" else "landscape"}.png")
        file.writeBytes(png)
        assertTrue(file.length() > 0)
    }

    private fun eachMode(name: String, content: @Composable (Boolean) -> Unit) {
        for (mode in listOf(ThemeMode.Light, ThemeMode.Dusk)) {
            for (portrait in listOf(true, false)) render(mode, portrait, name, content)
        }
    }

    private fun sheet(name: String, sheet: PhoneSheet) = eachMode(name) { portrait ->
        Box(Modifier.fillMaxSize().background(Primitives.Leaf500), contentAlignment = Alignment.BottomCenter) {
            PhoneSheetView(sheet, atlas, if (portrait) SheetLayout.Bottom else SheetLayout.Side) {}
        }
    }

    @Test
    fun theChoiceCardAndConfirm() {
        val (_, player) = world(150, luz)
        for ((name, view) in listOf(
            "future-choice" to FutureView(),
            "future-confirm" to FutureView(confirming = true),
        )) {
            val card = assertNotNull(player.futureChoiceFor(view, GameDate(150)))
            assertEquals(view.confirming, card.confirming)
            val ui = village().copy(hud = hud(player), futureChoice = card)
            eachMode(name) { WorldScreen(ui, onAction = {}, loadAtlas = { atlas }) }
        }
    }

    @Test
    fun aHelpersTalkBoxAndChoreSheet() {
        val helper = luz.copy(future = Future.HELPER)
        val (state, player) = world(151, helper)
        val talk = assertNotNull(state.childTalkUi(player, "child-1", null))
        assertEquals("Helper", talk.role)
        val map = map("house-1")
        val ui = WorldUiState(
            loading = false,
            hud = hud(player),
            map = map,
            arrival = Arrival(map.id, PixelPoint(4 * 16 + 8, 5 * 16), serial = 1),
            talk = talk,
        )
        eachMode("helper-talk") { WorldScreen(ui, onAction = {}, loadAtlas = { atlas }) }
        val chore = assertNotNull(state.choreSheet(player, "child-1", null, null))
        eachMode("helper-chore") { portrait ->
            Box(Modifier.fillMaxSize().background(Primitives.Leaf500), contentAlignment = Alignment.BottomCenter) {
                ChoreSheetView(chore, {}, if (portrait) SheetLayout.Bottom else SheetLayout.Side)
            }
        }
    }

    @Test
    fun peopleWithAMovedOutChild() {
        val (state, player) = world(152, luz.copy(future = Future.OWN_LIFE, movedOutOn = 150))
        val people = state.phonePeople(player, PeopleTab.All, null)
        assertTrue(people.family.any { it.kind == FamilyKind.Child })
        sheet("people-moved-out", PhoneSheet.PeopleApp(people))
        sheet("people-moved-out-profile", PhoneSheet.PeopleApp(state.phonePeople(player, PeopleTab.All, "child-1")))
    }

    @Test
    fun theFamilyThread() {
        val inbox = listOf(
            Notice(150, NoticeFrom.FAMILY, NoticeKind.MOVED_OUT, listOf("child-1", "Luz")),
            Notice(169, NoticeFrom.FAMILY, NoticeKind.FAMILY_LETTER, listOf("child-1", "Luz", "300")),
        )
        val (_, player) = world(169, luz.copy(future = Future.OWN_LIFE, movedOutOn = 150), inbox)
        val thread = phoneMessages(player, NoticeFrom.FAMILY)
        assertEquals(NoticeFrom.FAMILY, thread.open)
        sheet("family-thread", PhoneSheet.MessagesApp(thread))
        sheet("family-thread-list", PhoneSheet.MessagesApp(phoneMessages(player, open = null)))
    }
}
