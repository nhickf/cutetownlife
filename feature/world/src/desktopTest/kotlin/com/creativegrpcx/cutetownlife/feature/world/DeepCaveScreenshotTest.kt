package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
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
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.caveFloor
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image

/**
 * Renders the deep cave on screen (CTL-964) to docs/screenshots/CTL-964, Light and Dusk, portrait (412 x 915) and
 * landscape (915 x 412), with our art v33 (the pack art isn't here): the cave mouth with every elevator to 40, floor 33
 * (`Cave/Deep rock` under the darker tint), the bottom floor, the junkshop with the deep finds and the forge's gold ore.
 */
class DeepCaveScreenshotTest {
    private val out = File(designRepoRoot(), "docs/screenshots/CTL-964").apply { mkdirs() }

    private val atlas: Atlas by lazy {
        val dir = File(designRepoRoot(), "docs/design/atlas")
        val image = Image.makeFromEncoded(File(dir, "our-art-v33.png").readBytes()).toComposeImageBitmap()
        Atlas(image = image, sprites = Atlas.parse(File(dir, "our-art-v33.json").readText()))
    }

    private fun state(change: (Player) -> Player): Pair<GameState, Player> {
        val s = START.copy(players = START.players.map { if (it.human) change(it) else it })
        return s to s.players.first { it.human }
    }

    private fun shot(name: String, content: @Composable () -> Unit) {
        for ((modeName, mode) in listOf("light" to ThemeMode.Light, "dusk" to ThemeMode.Dusk)) {
            for ((orient, size) in listOf("portrait" to (412 to 915), "landscape" to (915 to 412))) {
                val png = ImageComposeScene(width = size.first, height = size.second, density = Density(1f)) {
                    CuteTownTheme(mode = mode) {
                        Box(
                            Modifier.fillMaxSize().background(Primitives.Leaf500),
                            contentAlignment = Alignment.Center,
                        ) { content() }
                    }
                }.use { it.render(0L).encodeToData(EncodedImageFormat.PNG)!!.bytes }
                val file = File(out, "$name-$modeName-$orient.png")
                file.writeBytes(png)
                assertTrue(file.length() > 0)
            }
        }
    }

    @Test
    fun caveMouthWithDeepElevators() {
        val (s, p) = state { it.copy(mining = it.mining.copy(pass = true, elevator = 40)) }
        shot("cave-mouth-deep") { CaveMouthSheetView(s.caveMouthSheet(p)) {} }
    }

    @Test
    fun floorThirtyThree() {
        val (s0, p0) = state { it.copy(mining = it.mining.copy(pass = true, elevator = 30, floor = 33)) }
        val (s, p) = s0 to p0.copy(mining = p0.mining.copy(rocksBroken = mapOf(33 to 3)))
        val cave = s.copy(players = s.players.map { if (it.id == p.id) p else it }).caveUi(p)!!
        shot("floor-33") { CaveFloorView(cave, {}, atlas = atlas) }
    }

    @Test
    fun theBottomFloor() {
        val (s0, p0) = state { it.copy(mining = it.mining.copy(pass = true, elevator = 40, floor = 40)) }
        val rocks = s0.caveFloor(p0.id, 40).size
        val p = p0.copy(mining = p0.mining.copy(rocksBroken = mapOf(40 to rocks - 2)))
        shot("floor-40") { CaveFloorView(s0.caveUi(p)!!, {}, atlas = atlas) }
    }

    @Test
    fun junkshopWithDeepFinds() {
        val (s, p) = state {
            val inv = listOf(
                ItemIds.SILVER_ORE,
                ItemIds.GOLD_ORE,
                ItemIds.JADE,
                ItemIds.SHELL_FOSSIL,
                ItemIds.FERN_FOSSIL,
            )
                .fold(it.inventory) { inv, id -> inv.add(id, 3, START.date) }
            it.copy(clock = Clock.at(9, 0), inventory = inv)
        }
        shot("junkshop-deep") { JunkshopSheetView(s.junkshopSheet(p)) {} }
    }

    @Test
    fun forgeWithGoldOre() {
        val (s, p) = state {
            val date = START.date
            it.copy(
                clock = Clock.at(9, 0),
                cash = 5_000,
                inventory = it.inventory.add(ItemIds.GOLD_ORE, 8, date).add(ItemIds.COAL, 2, date),
            )
        }
        shot("forge-gold-ore") { SmeltSheetView(s.smeltSheet(p), atlas) {} }
    }

    private companion object {
        val START = GameState.newSolo(seed = 1, role = Role.WORKER)
    }
}
