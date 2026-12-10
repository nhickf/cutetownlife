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
import com.creativegrpcx.cutetownlife.core.sim.Family
import com.creativegrpcx.cutetownlife.core.sim.Friendship
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Pet
import com.creativegrpcx.cutetownlife.core.sim.PetKind
import com.creativegrpcx.cutetownlife.core.sim.Placement
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.RingTier
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Spouse
import com.creativegrpcx.cutetownlife.core.sim.Weather
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image

/**
 * Renders children on screen (CTL-917, D-1304) to docs/screenshots/CTL-917, Light and Dusk, portrait (412 x 915) and
 * landscape (915 x 412): the start-family card, the arrival card, the baby in the crib, a child at home with the talk
 * box, and the People app's Family group and a child's profile. Our art only (our-art v29); the map's tiles are
 * placeholders.
 */
class FamilyScreenshotTest {
    private val out = File(designRepoRoot(), "docs/screenshots/CTL-917").apply { mkdirs() }

    private val atlas: Atlas by lazy {
        val dir = File(designRepoRoot(), "docs/design/atlas")
        val image = Image.makeFromEncoded(File(dir, "our-art-v29.png").readBytes()).toComposeImageBitmap()
        Atlas(image = image, sprites = Atlas.parse(File(dir, "our-art-v29.json").readText()))
    }

    private fun map(id: String) =
        TiledMap.parse(id, File(designRepoRoot(), "docs/design/maps/$id.tmj").readText()).withFestival(null)

    private val today = GameDate(40)

    private fun child(
        number: Int,
        name: String,
        pronoun: Pronoun,
        birthday: Int,
        adopted: Boolean,
        ageAtArrival: Int,
    ) = Child("child-$number", name, pronoun, GameDate(birthday), adopted, ageAtArrival)

    private val luz = child(1, "Luz", Pronoun.SHE, birthday = 40, adopted = false, ageAtArrival = 0)
    private val babyLuz = child(1, "Luz", Pronoun.SHE, birthday = 38, adopted = false, ageAtArrival = 0)
    private val mara = child(1, "Mara", Pronoun.SHE, birthday = 35, adopted = true, ageAtArrival = 1)

    /** Day 40, clear, 08:00: a farmer married to Ivy (moved in) with [kids] and [pieces] placed. */
    private fun world(
        kids: List<Child>,
        pieces: List<Placement> = emptyList(),
        cash: Long = 12_480,
        pet: Pet? = null,
    ): Pair<GameState, Player> {
        val solo = GameState.newSolo(seed = 1, role = Role.FARMER)
        val state = solo.copy(date = today, weather = Weather.CLEAR, storms = emptyList())
        val human = state.players.first { it.human }.let { me ->
            me.copy(
                clock = Clock.at(8, 0),
                cash = cash,
                pet = pet,
                strayAnswered = true,
                spouse = Spouse("ivy", since = GameDate(5), RingTier.SIMPLE, movedIn = true),
                family = Family(kids, me.family.expecting),
                furniture = me.furniture.copy(placed = me.furniture.placed + pieces),
                friendship = mapOf(
                    "ivy" to Friendship(points = 1_000, met = true, married = true),
                    "child-1" to Friendship(points = 230, met = true),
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

    private fun village(state: GameState, player: Player, change: (WorldUiState) -> WorldUiState): WorldUiState {
        val map = map("village-v1")
        return change(
            WorldUiState(
                loading = false,
                hud = hud(player),
                map = map,
                arrival = Arrival(map.id, map.spawns.getValue("player-start"), serial = 1),
            ),
        )
    }

    /** The player's house with the family pieces placed, the player at (4, 5). */
    private fun home(state: GameState, player: Player, change: (WorldUiState) -> WorldUiState): WorldUiState {
        val map = map("house-1").withFurniture(player.furniture.placed)
        val grid = CollisionGrid.of(map)
        // CTL-919: home from school (day 40 is a Friday), so the children are drawn.
        val kids = player.copy(clock = Clock.at(16, 0)).homeChildren(map, grid, state.date, null)
        return change(
            WorldUiState(
                loading = false,
                hud = hud(player),
                map = map,
                arrival = Arrival(map.id, PixelPoint(4 * 16 + 8, 5 * 16), serial = 1),
                tile = Tile(4, 4),
                homeChildren = kids,
            ),
        )
    }

    @Test
    fun theStartFamilyCard() {
        val (state, player) = world(emptyList())
        val card = assertNotNull(state.startFamilyUi(player))
        val ui = village(state, player) { it.copy(startFamilyOpen = true, startFamily = card) }
        eachMode("start-family") { WorldScreen(ui, onAction = {}, loadAtlas = { atlas }) }
    }

    @Test
    fun theStartFamilyCardWithoutCash() {
        val (state, player) = world(emptyList(), cash = 120)
        val card = assertNotNull(state.startFamilyUi(player))
        assertEquals("Not enough cash", card.adoptBlocked)
        val ui = village(state, player) { it.copy(startFamilyOpen = true, startFamily = card) }
        eachMode("start-family-no-cash") { WorldScreen(ui, onAction = {}, loadAtlas = { atlas }) }
    }

    @Test
    fun theArrivalCard() {
        val (_, player) = world(listOf(luz), listOf(Placement(FurnitureKind.CRIB, 1, 4)))
        val card = assertNotNull(player.arrivalFor(ArrivalView(), today) { false })
        assertTrue(card.headline.contains("Luz"))
        val state = world(listOf(luz)).first
        val ui = village(state, player) { it.copy(childArrival = card) }
        eachMode("arrival-card") { WorldScreen(ui, onAction = {}, loadAtlas = { atlas }) }
    }

    @Test
    fun theBabyInTheCrib() {
        val (state, player) = world(listOf(babyLuz), listOf(Placement(FurnitureKind.CRIB, 1, 4)))
        val ui = home(state, player) { it }
        assertEquals(1, ui.homeChildren.size)
        eachMode("baby-in-crib") { WorldScreen(ui, onAction = {}, loadAtlas = { atlas }) }
    }

    @Test
    fun aChildAtHomeWithTheTalkBox() {
        val (state, player) = world(listOf(mara), listOf(Placement(FurnitureKind.CHILD_BED, 5, 3)))
        val ui = home(state, player) { it }
        assertEquals(1, ui.homeChildren.size)
        val talk = assertNotNull(state.childTalkUi(player, "child-1", null))
        assertEquals(CHILD_GIRL_LOOK, talk.figure, "CTL-977c: an atlas look, drawn with CharacterFigure")
        val shown = ui.copy(talk = talk)
        eachMode("child-talk") { WorldScreen(shown, onAction = {}, loadAtlas = { atlas }) }
    }

    @Test
    fun theFamilyGroupAndAChildProfile() {
        val (state, player) = world(
            listOf(mara),
            pet = Pet(PetKind.CAT, "Mochi", caredOn = 40, lastCaredOn = 40),
        )
        val people = state.phonePeople(player, PeopleTab.All, null)
        assertTrue(people.family.any { it.kind == FamilyKind.Child })
        val profile = state.phonePeople(player, PeopleTab.All, "child-1")
        assertTrue(assertNotNull(profile.child).growsUp!!.startsWith("Grows up on"))
        for ((name, data) in listOf("people-family" to people, "child-profile" to profile)) {
            eachMode(name) { portrait ->
                Box(Modifier.fillMaxSize().background(Primitives.Leaf500), contentAlignment = Alignment.BottomCenter) {
                    PhoneSheetView(
                        PhoneSheet.PeopleApp(data),
                        atlas,
                        if (portrait) SheetLayout.Bottom else SheetLayout.Side,
                    ) {}
                }
            }
        }
    }
}
