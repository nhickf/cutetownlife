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
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.render.CollisionGrid
import com.creativegrpcx.cutetownlife.core.render.PixelPoint
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import com.creativegrpcx.cutetownlife.core.sim.Friendship
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Pet
import com.creativegrpcx.cutetownlife.core.sim.PetKind
import com.creativegrpcx.cutetownlife.core.sim.Placement
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Quality
import com.creativegrpcx.cutetownlife.core.sim.RingTier
import com.creativegrpcx.cutetownlife.core.sim.Role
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
 * Renders the pet on screen (CTL-908, D-1304) to docs/screenshots/CTL-908, Light and Dusk, portrait (412 x 915) and
 * landscape (915 x 412): the pet at home with the context button reading Pet, the care sheet, the stray's card and the
 * People app's Family group. Our art only (our-art v27: the pets, the pet bed, the pet treat); the map's tiles and the
 * people are placeholders. The creation step's shots are feature:setup's PetCreateScreenshotTest.
 */
class PetScreenshotTest {
    private val out = File(designRepoRoot(), "docs/screenshots/CTL-908").apply { mkdirs() }

    private val atlas: Atlas by lazy {
        val dir = File(designRepoRoot(), "docs/design/atlas")
        val image = Image.makeFromEncoded(File(dir, "our-art-v27.png").readBytes()).toComposeImageBitmap()
        Atlas(image = image, sprites = Atlas.parse(File(dir, "our-art-v27.json").readText()))
    }

    private fun map(id: String) =
        TiledMap.parse(id, File(designRepoRoot(), "docs/design/maps/$id.tmj").readText()).withFestival(null)

    /** Year 1, day 12, clear, 08:00: a farmer with [pet], the pet bed placed at (3, 3), the bag stocked for care. */
    private fun world(pet: Pet?, stray: PetKind? = null, spouse: Boolean = false): Pair<GameState, Player> {
        val solo = GameState.newSolo(seed = 1, role = Role.FARMER)
        val today = GameDate(12)
        val state = solo.copy(date = today, weather = Weather.CLEAR, storms = emptyList())
        val human = state.players.first { it.human }.let { me ->
            me.copy(
                clock = Clock.at(8, 0),
                cash = 2_480,
                pet = pet,
                strayOffer = stray,
                strayAnswered = false,
                furniture = me.furniture.copy(
                    placed = me.furniture.placed + Placement(FurnitureKind.PET_BED, 3, 3),
                ),
                inventory = me.inventory
                    .add(ItemIds.PET_TREAT, 3, today, Quality.NORMAL)
                    .add(ItemIds.TILAPIA, 2, today, Quality.NORMAL),
                friendship = if (spouse) {
                    mapOf(
                        "ivy" to Friendship(points = 1_000, met = true, married = true),
                    )
                } else {
                    emptyMap()
                },
                spouse = if (spouse) Spouse("ivy", since = GameDate(5), RingTier.SIMPLE, movedIn = true) else null,
            )
        }
        val full = state.copy(players = state.players.map { if (it.id == human.id) human else it })
        return full to human
    }

    private fun hud(state: GameState, player: Player) = HudUi(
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

    /** The player's house with the pet and the placed bed, the player at (4, 4) beside the pet. */
    private fun home(state: GameState, player: Player, care: Boolean = false): WorldUiState {
        val map = map("house-1").withFurniture(player.furniture.placed)
        val pet = assertNotNull(player.homePet(map, CollisionGrid.of(map), state.date.day))
        assertEquals(3, pet.tile.x)
        assertEquals(4, pet.tile.y)
        val reach = state.petVerb(player)
        assertEquals(Verb.Pet, reach.verb)
        return WorldUiState(
            loading = false,
            hud = hud(state, player),
            map = map,
            arrival = Arrival(map.id, PixelPoint(4 * 16 + 8, 5 * 16), serial = 1),
            tile = com.creativegrpcx.cutetownlife.core.render.Tile(4, 4),
            inReach = reach,
            homePet = pet,
            petCareView = if (care) PetCareView() else null,
            petCare = if (care) state.petCareSheet(player, PetCareView()) else null,
        )
    }

    @Test
    fun thePetAtHomeWithThePetButton() {
        val (state, player) = world(Pet(PetKind.CAT, "Mochi", lastCaredOn = 12))
        val ui = home(state, player)
        eachMode("pet-at-home") { WorldScreen(ui, onAction = {}, loadAtlas = { atlas }) }
    }

    @Test
    fun theCareSheet() {
        val (state, player) = world(Pet(PetKind.CAT, "Mochi", lastCaredOn = 12))
        val ui = home(state, player, care = true)
        val sheet = assertNotNull(ui.petCare)
        assertEquals(ItemIds.PET_TREAT, sheet.rows.first().itemId)
        assertEquals(2, sheet.rows.size)
        eachMode("care-sheet") { WorldScreen(ui, onAction = {}, loadAtlas = { atlas }) }
    }

    @Test
    fun theStrayCard() {
        val (state, player) = world(pet = null, stray = PetKind.DOG)
        val card = assertNotNull(strayCard(player, StrayView(), state.date.day))
        val map = map("village-v1")
        val spawn = map.spawns.getValue("player-start")
        val ui = WorldUiState(
            loading = false,
            hud = hud(state, player),
            map = map,
            arrival = Arrival(map.id, spawn, serial = 1),
            stray = card,
        )
        eachMode("stray-card") { WorldScreen(ui, onAction = {}, loadAtlas = { atlas }) }
    }

    @Test
    fun theFamilyGroupInThePeopleApp() {
        val (state, player) = world(Pet(PetKind.CAT, "Mochi", caredOn = 12, lastCaredOn = 12), spouse = true)
        val people = state.phonePeople(player, PeopleTab.All, null)
        assertEquals(listOf(FamilyKind.Spouse, FamilyKind.Pet), people.family.map { it.kind })
        eachMode("people-family") { portrait ->
            Box(Modifier.fillMaxSize().background(Primitives.Leaf500), contentAlignment = Alignment.BottomCenter) {
                PhoneSheetView(
                    PhoneSheet.PeopleApp(people),
                    atlas,
                    if (portrait) SheetLayout.Bottom else SheetLayout.Side,
                ) {}
            }
        }
    }
}
