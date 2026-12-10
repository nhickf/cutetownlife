package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import com.creativegrpcx.cutetownlife.core.designsystem.LocalDesktopSheets
import com.creativegrpcx.cutetownlife.core.designsystem.ThemeMode
import com.creativegrpcx.cutetownlife.core.designsystem.ToastMessage
import com.creativegrpcx.cutetownlife.core.designsystem.ToastType
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.FurnitureKind
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Placement
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.PlayerAction
import com.creativegrpcx.cutetownlife.core.sim.Quality
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Skill
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import com.creativegrpcx.cutetownlife.core.sim.reduce
import com.creativegrpcx.cutetownlife.core.sim.xp
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image

/**
 * Renders the kitchen counter's sheet (CTL-887) to docs/screenshots/CTL-887 in Light and Dusk, portrait (412 x 915)
 * and landscape (915 x 412): the sheet at Cooking 3 with braised pork locked, and the sheet after cooking a vegetable
 * stew (updated lines, the toast); plus the bag's Food tab with a gold braised pork. Our art only (the Dish sprites of
 * our-art v24); the map is the real house with placeholder tiles.
 */
class CookingScreenshotTest {
    private val out = File(repoRoot(), "docs/screenshots/CTL-887").apply { mkdirs() }

    private fun repoRoot(): File {
        System.getProperty("repoRoot")?.let { return File(it) }
        var dir: File? = File("").absoluteFile
        while (dir != null && !File(dir, "docs/plan").exists()) dir = dir.parentFile
        return dir ?: File("").absoluteFile
    }

    /** Our own art (in git): the dish pictures; everything else stays a placeholder. */
    private fun dishAtlas(): Atlas {
        val dir = File(repoRoot(), "docs/design/atlas")
        val json = File(dir, "our-art-v24.json").readText()
        val image = Image.makeFromEncoded(File(dir, "our-art-v24.png").readBytes()).toComposeImageBitmap()
        return Atlas(image = image, sprites = Atlas.parse(json).filterKeys { it.startsWith("Dish/") })
    }

    private fun kitchenState(): GameState {
        val start = GameState.newSolo(seed = 1, role = Role.FARMER)
        val date = GameDate(9)
        val state = start.copy(date = date)
        return state.copy(
            players = state.players.map { p ->
                if (!p.human) {
                    p
                } else {
                    p.copy(
                        clock = Clock.at(10, 30),
                        stamina = 90,
                        skillMilliXp = mapOf(Skill.COOKING to 400L * 1_000),
                        furniture = p.furniture.copy(
                            placed = p.furniture.placed + Placement(FurnitureKind.KITCHEN_COUNTER, 3, 4),
                        ),
                        inventory = p.inventory
                            .add(ItemIds.RICE, 3, date)
                            .add(ItemIds.EGG, 12, date)
                            .add(ItemIds.EGGPLANT, 4, date)
                            .add(ItemIds.PUMPKIN, 4, date)
                            .add(ItemIds.TOMATO, 5, date)
                            .add(ItemIds.MILKFISH, 1, GameDate(7))
                            .add(ItemIds.TILAPIA, 2, GameDate(8))
                            .add(ItemIds.CHICKEN_MEAT, 1, date),
                    )
                }
            },
        )
    }

    private fun GameState.human(): Player = players.first { it.human }

    private fun world(state: GameState, batches: Map<String, Int>, toast: ToastMessage? = null): WorldUiState {
        val map = RealMaps.map("house-1")
        val human = state.human()
        return WorldUiState(
            loading = false,
            hud = HudUi(
                time = human.clock.toString(),
                afterMidnight = false,
                date = "Dry 9 · Tue",
                weather = WeatherIcon.Clear,
                cash = "₱2,480",
                stamina = human.stamina,
                maxStamina = 100,
            ),
            map = map,
            arrival = Arrival(map.id, map.spawns.getValue("door"), serial = 1),
            cookBatches = batches,
            cook = state.cookSheet(human, batches),
            toast = toast,
        )
    }

    /** [name] at the top of the sheet, and [name]-bottom scrolled down to the last row. */
    private fun shot(name: String, content: @androidx.compose.runtime.Composable (ThemeMode) -> Unit) {
        shotAt(name, scrolled = false, content)
        shotAt("$name-bottom", scrolled = true, content)
    }

    @OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
    private fun shotAt(
        name: String,
        scrolled: Boolean,
        content: @androidx.compose.runtime.Composable (ThemeMode) -> Unit,
    ) {
        for ((modeName, mode) in listOf("light" to ThemeMode.Light, "dusk" to ThemeMode.Dusk)) {
            for ((orient, size) in listOf("portrait" to (412 to 915), "landscape" to (915 to 412))) {
                val png = ImageComposeScene(width = size.first, height = size.second, density = Density(1f)) {
                    CompositionLocalProvider(LocalDesktopSheets provides false) {
                        CuteTownTheme(mode = mode) { content(mode) }
                    }
                }.use {
                    it.render(0L)
                    it.render(600_000_000L)
                    if (scrolled) {
                        val x = size.first - 100f
                        val y = size.second - 40f
                        val touch = androidx.compose.ui.input.pointer.PointerType.Touch
                        val event = androidx.compose.ui.input.pointer.PointerEventType
                        fun at(dy: Float) = androidx.compose.ui.geometry.Offset(x, y - dy)
                        repeat(4) { _ ->
                            it.sendPointerEvent(event.Press, at(0f), type = touch)
                            for (step in 1..20) it.sendPointerEvent(event.Move, at(step * 15f), type = touch)
                            it.sendPointerEvent(event.Release, at(300f), type = touch)
                            it.render(1_000_000_000L)
                        }
                    }
                    it.render(1_200_000_000L).encodeToData(EncodedImageFormat.PNG)!!.bytes
                }
                val file = File(out, "$name-$modeName-$orient.png")
                file.writeBytes(png)
                assertTrue(file.length() > 0)
            }
        }
    }

    @Test
    fun rendersTheSheetWithOneLockedRow() {
        val state = kitchenState()
        val batches = mapOf(ItemIds.FRIED_EGG_RICE to 2)
        val ui = world(state, batches)
        val sheet = assertNotNull(ui.cook)
        // Braised pork, CTL-924's two: the sweet rice cake (Cooking 4) and the seafood platter (Cooking 6), and CTL-930's
        // whole roast pig (Cooking 8).
        assertEquals(4, sheet.rows.count { it.locked })
        assertEquals(
            listOf("Cooking 4", "Cooking 4", "Cooking 6", "Cooking 8"),
            sheet.rows.filter { it.locked }.map { it.lockLine },
        )
        val atlas = dishAtlas()
        shot("sheet") { WorldScreen(ui, onAction = {}, loadAtlas = { atlas }) }
    }

    @Test
    fun rendersTheSheetAfterCooking() {
        val before = kitchenState()
        val human = before.human()
        val xpBefore = human.xp(Skill.COOKING)
        val after = reduce(before, PlayerAction(human.id, Action.Cook(ItemIds.VEGETABLE_STEW, 1))).state
        val xp = after.human().xp(Skill.COOKING) - xpBefore
        assertTrue(xp > 0)
        val portions = after.human().inventory.count(ItemIds.VEGETABLE_STEW)
        val message = cookedToast(ItemIds.VEGETABLE_STEW, portions, xp)
        val ui = world(after, emptyMap(), ToastMessage(message, ToastType.Positive))
        val atlas = dishAtlas()
        shot("after-cooking") { WorldScreen(ui, onAction = {}, loadAtlas = { atlas }) }
    }

    @Test
    fun rendersTheBagFoodTabWithAGoldBraisedPork() {
        val start = kitchenState()
        val human = start.human().let {
            it.copy(
                stamina = 40,
                inventory = it.inventory
                    .add(ItemIds.BRAISED_PORK, 1, start.date, Quality.GOLD)
                    .add(ItemIds.BRAISED_PORK, 2, start.date)
                    .add(ItemIds.VEGETABLE_STEW, 1, start.date, Quality.GOLD),
            )
        }
        val state = start.copy(players = start.players.map { if (it.id == human.id) human else it })
        val sheet = state.bagSheet(human, ItemIds.BRAISED_PORK, Quality.GOLD)
        val ui = world(state, emptyMap()).copy(cook = null, bag = sheet)
        val atlas = dishAtlas()
        for ((modeName, mode) in listOf("light" to ThemeMode.Light)) {
            val png = ImageComposeScene(width = 412, height = 915, density = Density(1f)) {
                CompositionLocalProvider(LocalDesktopSheets provides false) {
                    CuteTownTheme(mode = mode) { WorldScreen(ui, onAction = {}, loadAtlas = { atlas }) }
                }
            }.use {
                it.render(0L)
                it.render(600_000_000L).encodeToData(EncodedImageFormat.PNG)!!.bytes
            }
            File(out, "bag-food-$modeName-portrait.png").writeBytes(png)
        }
    }
}
