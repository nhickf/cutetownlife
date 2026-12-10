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
import com.creativegrpcx.cutetownlife.core.model.FurnitureKind
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Placement
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Scorch
import com.creativegrpcx.cutetownlife.core.sim.Skill
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image

/**
 * Renders fire on screen (CTL-966) to docs/screenshots/CTL-966 from the engine's real state: the morning card with a
 * kitchen fire, the HUD's Scorched chip and its card, the Kitchen sheet while scorched, and the Hardware Store's Tools
 * tab with the fire extinguisher and the kitchen repair rows; each in Light and Dusk, phone portrait and landscape. No
 * pack art: the pictures come from our own art sheet (v34, in git, with Upgrade/Extinguisher).
 */
class FireCtl966ScreenshotTest {
    private val out = File(System.getProperty("screenshotsOut") ?: "build/screenshots", "CTL-966").apply { mkdirs() }
    private val docs = File(System.getProperty("screenshotsOut") ?: "../../docs/screenshots").parentFile

    private val atlas: Atlas by lazy {
        val dir = File(docs, "design/atlas")
        val image = Image.makeFromEncoded(File(dir, "our-art-v34.png").readBytes()).toComposeImageBitmap()
        val sprites = Atlas.parse(File(dir, "our-art-v34.json").readText()).filterKeys {
            it.startsWith("Icon/") || it.startsWith("Upgrade/") || it.startsWith("Dish/")
        }
        Atlas(image = image, sprites = sprites)
    }

    /** A farmer at 10:00 with ₱3,000, Cooking 4, eggs and rice, and a placed kitchen counter scorched last night. */
    private val world: Pair<GameState, Player> = run {
        val start = GameState.newSolo(seed = 1, role = Role.FARMER)
        val me = start.players.first { it.human }
        val day = start.date.day
        val human = me.copy(
            clock = Clock.at(10, 0),
            cash = 3_000,
            scorched = Scorch(since = day),
            furniture = me.furniture.copy(
                placed = me.furniture.placed + Placement(FurnitureKind.KITCHEN_COUNTER, 3, 4),
            ),
            skillMilliXp = me.skillMilliXp + (Skill.COOKING to 1_000_000L),
            inventory = me.inventory.add(ItemIds.EGG, 8, start.date).add(ItemIds.RICE, 4, start.date),
        )
        val state = start.copy(players = start.players.map { if (it.id == human.id) human else it })
        state to human
    }

    private fun shot(
        name: String,
        mode: ThemeMode,
        portrait: Boolean,
        tall: Boolean,
        content: @Composable (SheetLayout) -> Unit,
    ) {
        val (width, height) = if (portrait) 412 to (if (tall) 1400 else 915) else 915 to (if (tall) 1100 else 412)
        val png = ImageComposeScene(width = width, height = height, density = Density(1f)) {
            CuteTownTheme(mode = mode) {
                Box(Modifier.fillMaxSize().background(Primitives.Leaf500), contentAlignment = Alignment.BottomCenter) {
                    content(if (portrait) SheetLayout.Bottom else SheetLayout.Side)
                }
            }
        }.use { it.render(0L).encodeToData(EncodedImageFormat.PNG)!!.bytes }
        val file = File(
            out,
            "$name-${if (mode == ThemeMode.Light) "light" else "dusk"}-${if (portrait) "portrait" else "landscape"}.png",
        )
        file.writeBytes(png)
        assertTrue(file.length() > 0)
    }

    private fun eachMode(name: String, tall: Boolean = false, content: @Composable (SheetLayout) -> Unit) {
        for (mode in listOf(ThemeMode.Light, ThemeMode.Dusk)) {
            for (portrait in listOf(true, false)) shot(name, mode, portrait, tall, content)
        }
    }

    @Test
    fun morningCardWithAFire() {
        val (state, _) = world
        val card = MorningCard("Dry 13 · Sat", WeatherIcon.Clear, "Clear all day", listOf("Payday is tomorrow."))
            .withIncidents(null, null, state.tunables.drama, fire = true)
        assertEquals("A kitchen fire in the night. Nobody was hurt.", card.today.first())
        eachMode("morning-fire") { MorningCardPanel(card, {}, Modifier.padding(8.dp)) }
    }

    @Test
    fun scorchedCard() {
        val (state, player) = world
        val card = assertNotNull(state.scorchedCard(player))
        eachMode("scorched-card") { ScorchedCardPanel(card, {}, Modifier.padding(8.dp)) }
    }

    @Test
    fun hudWithTheScorchedChip() {
        val hud = HudUi(
            time = "10:00",
            afterMidnight = false,
            date = "Dry 13 · Sat",
            weather = WeatherIcon.Clear,
            cash = "₱3,000",
            stamina = 60,
            maxStamina = 90,
            scorched = true,
        )
        eachMode("hud-scorched-chip") {
            Box(Modifier.fillMaxSize().padding(8.dp), contentAlignment = Alignment.TopEnd) {
                HudStatus(hud, onStamina = {}, atlas = atlas)
            }
        }
    }

    @Test
    fun kitchenSheetScorched() {
        val (state, player) = world
        val sheet = state.cookSheet(player, emptyMap())
        assertNotNull(sheet.scorched)
        assertTrue(sheet.rows.none { it.canCook })
        assertTrue(sheet.rows.filterNot { it.locked }.all { it.why == SCORCHED })
        eachMode("kitchen-scorched", tall = true) { CookSheetView(sheet, atlas) {} }
    }

    @Test
    fun extinguisherAndRepairRows() {
        val (state, player) = world
        val sheet = state.storeSheet(player, StoreTab.Tools)
        assertEquals(1, sheet.rows.count { it.name == "Fire extinguisher" })
        val repair = sheet.rows.single { it.name == "Kitchen repair" }
        assertTrue(repair.enabled)
        // The fire's rows with the door lock above them (the tier 2 tools above those are unchanged).
        val fire = setOf("Door lock", "Fire extinguisher", "Kitchen repair")
        eachMode("extinguisher-repair-rows", tall = true) {
            StoreSheetView(sheet.copy(rows = sheet.rows.filter { it.name in fire }), atlas) {}
        }
        // The repair row Disabled with the refusal: short of cash.
        val short = state.storeSheet(player.copy(cash = 300), StoreTab.Tools)
        assertFalse(short.rows.single { it.name == "Kitchen repair" }.enabled)
        eachMode("repair-row-short", tall = true) {
            StoreSheetView(short.copy(rows = short.rows.filter { it.name in fire }), atlas) {}
        }
    }
}
