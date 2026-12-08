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
import com.creativegrpcx.cutetownlife.core.sim.GameState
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
 * Renders school and teaching on screen (CTL-919) to docs/screenshots/CTL-919, Light and Dusk, portrait (412 x 915) and
 * landscape (915 x 412): the Teach sheet over a child's talk box, a teen's chore sheet and the People app's child
 * profile with school skills. Our art only; the map's tiles are placeholders.
 */
class SchoolScreenshotTest {
    private val out = File(designRepoRoot(), "docs/screenshots/CTL-919").apply { mkdirs() }

    private val atlas: Atlas by lazy {
        val dir = File(designRepoRoot(), "docs/design/atlas")
        val image = Image.makeFromEncoded(File(dir, "our-art-v29.png").readBytes()).toComposeImageBitmap()
        Atlas(image = image, sprites = Atlas.parse(File(dir, "our-art-v29.json").readText()))
    }

    private fun map(id: String) =
        TiledMap.parse(id, File(designRepoRoot(), "docs/design/maps/$id.tmj").readText()).withFestival(null)

    /** Day 40 (a Friday, clear), 16:00: a married farmer with four plots planted, XP in three skills and [kid]. */
    private fun world(kid: Child): Pair<GameState, Player> {
        val solo = GameState.newSolo(seed = 1, role = Role.FARMER)
        val state = solo.copy(date = GameDate(40), weather = Weather.CLEAR, storms = emptyList())
        val human = state.players.first { it.human }.let { me ->
            me.copy(
                clock = Clock.at(16, 0),
                cash = 12_480,
                strayAnswered = true,
                spouse = Spouse("ivy", since = GameDate(5), RingTier.SIMPLE, movedIn = true),
                family = Family(listOf(kid), me.family.expecting),
                plots = me.plots.mapIndexed { i, plot ->
                    if (i < 4) Plot.Growing(ItemIds.TOMATO, 2, false, 10, 20, 0) else plot
                },
                skillMilliXp = mapOf(Skill.FARMING to 450_000L, Skill.BUSINESS to 120_000L, Skill.COOKING to 60_000L),
                friendship = mapOf(
                    "ivy" to Friendship(points = 1_000, met = true, married = true),
                    kid.id to Friendship(points = 230, met = true),
                ),
            )
        }
        return state.copy(players = state.players.map { if (it.id == human.id) human else it }) to human
    }

    private val luz = Child(
        "child-1",
        "Luz",
        Pronoun.SHE,
        GameDate(30),
        adopted = true,
        ageAtArrival = 1,
        skills = mapOf(Skill.FARMING to 60, Skill.COOKING to 20),
    )
    private val teenLuz = Child(
        "child-1", "Luz", Pronoun.SHE, GameDate(30), adopted = true, ageAtArrival = 2,
        skills = mapOf(Skill.FARMING to 140, Skill.FISHING to 60, Skill.BUSINESS to 25, Skill.COOKING to 90),
        chore = Chore.WATER_CROPS,
        choreEveryDay = true,
    )

    private fun hud(player: Player) = HudUi(
        time = "16:00",
        afterMidnight = false,
        date = "Dry 12 · Fri",
        weather = WeatherIcon.Clear,
        cash = "₱${player.cash}",
        stamina = player.stamina,
        maxStamina = 100,
    )

    private fun render(
        mode: ThemeMode,
        portrait: Boolean,
        name: String,
        tall: Boolean,
        content: @Composable (Boolean) -> Unit,
    ) {
        // Tall: the profile's sheet scrolls on a phone; this shows the whole of it.
        val (w, h) = if (portrait) 412 to (if (tall) 1500 else 915) else 915 to (if (tall) 1100 else 412)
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

    private fun eachMode(name: String, tall: Boolean = false, content: @Composable (Boolean) -> Unit) {
        for (mode in listOf(ThemeMode.Light, ThemeMode.Dusk)) {
            for (portrait in listOf(true, false)) render(mode, portrait, name, tall, content)
        }
    }

    @Test
    fun theTeachSheet() {
        val (state, player) = world(luz)
        val sheet = assertNotNull(state.teachSheet(player, "child-1"))
        assertEquals(3, sheet.rows.size)
        val talk = assertNotNull(state.childTalkUi(player, "child-1", null))
        val map = map("house-1")
        val ui = WorldUiState(
            loading = false,
            hud = hud(player),
            map = map,
            arrival = Arrival(map.id, PixelPoint(4 * 16 + 8, 5 * 16), serial = 1),
            talk = talk,
            teachSheet = sheet,
        )
        eachMode("teach-sheet") { WorldScreen(ui, onAction = {}, loadAtlas = { atlas }) }
    }

    @Test
    fun theTeenChoreSheet() {
        val (state, player) = world(teenLuz)
        val sheet = assertNotNull(state.choreSheet(player, "child-1", null, null))
        assertEquals("A chore for Luz", sheet.title)
        eachMode("teen-chore-sheet") { portrait ->
            Box(Modifier.fillMaxSize().background(Primitives.Leaf500), contentAlignment = Alignment.BottomCenter) {
                ChoreSheetView(sheet, {}, if (portrait) SheetLayout.Bottom else SheetLayout.Side)
            }
        }
    }

    @Test
    fun theChildProfileWithSchoolSkills() {
        val (state, _) = world(teenLuz)
        val player = state.players.first { it.human }
        val profile = state.phonePeople(player, PeopleTab.All, "child-1")
        assertNotNull(assertNotNull(profile.child).school)
        eachMode("child-profile-school", tall = true) { portrait ->
            Box(Modifier.fillMaxSize().background(Primitives.Leaf500), contentAlignment = Alignment.BottomCenter) {
                PhoneSheetView(
                    PhoneSheet.PeopleApp(profile),
                    atlas,
                    if (portrait) SheetLayout.Bottom else SheetLayout.Side,
                ) {}
            }
        }
    }
}
