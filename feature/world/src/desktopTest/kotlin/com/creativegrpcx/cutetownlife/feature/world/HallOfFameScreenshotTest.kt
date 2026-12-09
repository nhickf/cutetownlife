package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import com.creativegrpcx.cutetownlife.core.designsystem.Primitives
import com.creativegrpcx.cutetownlife.core.designsystem.SheetLayout
import com.creativegrpcx.cutetownlife.core.designsystem.ThemeMode
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Plaque
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat

/**
 * Renders the Hall of Fame sheet (CTL-949) to docs/screenshots/CTL-949, Light and Dusk, portrait (412 x 915) and
 * landscape (915 x 412): the Everyone tab, the Yours tab and an opened plaque. Placeholder art only.
 */
class HallOfFameScreenshotTest {
    private val out = File(designRepoRoot(), "docs/screenshots/CTL-949").apply { mkdirs() }

    private fun state(): GameState {
        val start = GameState.newSolo(seed = 1, role = Role.FARMER).copy(date = GameDate(40))
        val mara = start.players.first { !it.human }.id
        return start.copy(
            players = start.players.map {
                when {
                    it.human -> it.copy(plaques = mapOf(Plaque.EVERY_FISH to 30, Plaque.GOLD_CROPS to 36))

                    it.id == mara -> it.copy(
                        name = "Mara",
                        plaques = mapOf(Plaque.EVERY_FISH to 21, Plaque.TERM_AS_CHIEF to 28),
                    )

                    else -> it
                }
            },
        )
    }

    private fun shot(name: String, view: HallOfFameView) {
        val state = state()
        val viewer: Player = state.players.first { it.human }
        val ui = state.hallOfFameSheet(viewer, view)
        for ((modeName, mode) in listOf("light" to ThemeMode.Light, "dusk" to ThemeMode.Dusk)) {
            for ((orient, size) in listOf("portrait" to (412 to 915), "landscape" to (915 to 412))) {
                val layout = if (orient == "portrait") SheetLayout.Bottom else SheetLayout.Side
                val png = ImageComposeScene(width = size.first, height = size.second, density = Density(1f)) {
                    CuteTownTheme(mode = mode) { Backdrop { HallOfFameSheetView(ui, {}, layout) } }
                }.use { it.render(0L).encodeToData(EncodedImageFormat.PNG)!!.bytes }
                val file = File(out, "$name-$modeName-$orient.png")
                file.writeBytes(png)
                assertTrue(file.length() > 0)
            }
        }
    }

    @Composable
    private fun Backdrop(content: @Composable () -> Unit) {
        Box(Modifier.fillMaxSize().background(Primitives.Leaf500), contentAlignment = Alignment.BottomCenter) {
            content()
        }
    }

    @Test
    fun everyone() = shot("everyone", HallOfFameView(HallTab.Everyone))

    @Test
    fun yours() = shot("yours", HallOfFameView(HallTab.Yours))

    @Test
    fun plaque() = shot("plaque", HallOfFameView(HallTab.Everyone, Plaque.EVERY_FISH))
}
