package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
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
import com.creativegrpcx.cutetownlife.core.designsystem.SheetLayout
import com.creativegrpcx.cutetownlife.core.designsystem.ThemeMode
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.sim.BookEntry
import com.creativegrpcx.cutetownlife.core.sim.CollectionSet
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Quality
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.collectionEntries
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image

/**
 * Renders the Collection app's Mined tab with the deep cave finds (CTL-963) to docs/screenshots/CTL-963, Light and Dusk,
 * portrait (412 x 915) and landscape (915 x 412), drawn with our art v33 (the pack art isn't here): the page with gold
 * ore, jade, the shell fossil and the ruby found and the fern fossil not, the jade's entry and the fern fossil's hint.
 */
class DeepFindsScreenshotTest {
    private val out = File(designRepoRoot(), "docs/screenshots/CTL-963").apply { mkdirs() }

    private val atlas: Atlas by lazy {
        val dir = File(designRepoRoot(), "docs/design/atlas")
        val image = Image.makeFromEncoded(File(dir, "our-art-v33.png").readBytes()).toComposeImageBitmap()
        Atlas(image = image, sprites = Atlas.parse(File(dir, "our-art-v33.json").readText()))
    }

    private val found = mapOf(
        ItemIds.STONE to Quality.NORMAL,
        ItemIds.COPPER_ORE to Quality.SILVER,
        ItemIds.GOLD_ORE to Quality.SILVER,
        ItemIds.JADE to Quality.GOLD,
        ItemIds.SHELL_FOSSIL to Quality.NORMAL,
        ItemIds.RUBY to Quality.NORMAL,
    )

    private fun state(): GameState {
        val start = GameState.newSolo(seed = 1, role = Role.FARMER).copy(date = GameDate(40))
        val book = found.map { (id, q) -> id to BookEntry(33, q, 3L) }.toMap()
        return start.copy(players = start.players.map { if (it.human) it.copy(book = book) else it })
    }

    private fun shot(name: String, content: @Composable (Boolean) -> Unit) {
        for ((modeName, mode) in listOf("light" to ThemeMode.Light, "dusk" to ThemeMode.Dusk)) {
            for ((orient, size) in listOf("portrait" to (412 to 915), "landscape" to (915 to 412))) {
                val portrait = orient == "portrait"
                val png = ImageComposeScene(width = size.first, height = size.second, density = Density(1f)) {
                    CuteTownTheme(mode = mode) { content(portrait) }
                }.use { it.render(0L).encodeToData(EncodedImageFormat.PNG)!!.bytes }
                val file = File(out, "$name-$modeName-$orient.png")
                file.writeBytes(png)
                assertTrue(file.length() > 0)
            }
        }
    }

    @Composable
    private fun Backdrop(content: @Composable BoxScope.() -> Unit) {
        Box(Modifier.fillMaxSize().background(Primitives.Leaf500), contentAlignment = Alignment.BottomCenter) {
            content()
        }
    }

    private fun page(name: String, view: BookView) {
        val state = state()
        val sheet = PhoneSheet.CollectionApp(state.phoneBook(state.players.first { it.human }, view))
        shot(name) { portrait ->
            Backdrop {
                PhoneSheetView(sheet, atlas, if (portrait) SheetLayout.Bottom else SheetLayout.Side) {}
            }
        }
    }

    @Test
    fun minedPage() {
        assertTrue(ItemIds.FERN_FOSSIL in collectionEntries(CollectionSet.MINED))
        page("mined-page", BookView(CollectionSet.MINED))
    }

    @Test
    fun jadeEntry() = page("jade-entry", BookView(CollectionSet.MINED, open = ItemIds.JADE))

    @Test
    fun fossilNotFound() = page("fossil-not-found", BookView(CollectionSet.MINED, open = ItemIds.FERN_FOSSIL))
}
