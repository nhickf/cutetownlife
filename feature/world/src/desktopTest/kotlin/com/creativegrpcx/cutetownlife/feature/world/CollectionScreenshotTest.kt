package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import com.creativegrpcx.cutetownlife.core.designsystem.Primitives
import com.creativegrpcx.cutetownlife.core.designsystem.SheetLayout
import com.creativegrpcx.cutetownlife.core.designsystem.ThemeMode
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.sim.BookEntry
import com.creativegrpcx.cutetownlife.core.sim.CollectionProgress
import com.creativegrpcx.cutetownlife.core.sim.CollectionSet
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.NewFind
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Quality
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Tunables
import com.creativegrpcx.cutetownlife.core.sim.collectionEntries
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import com.creativegrpcx.cutetownlife.core.ui.firstFindCard
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat

/**
 * Renders the Collection app (CTL-946) to docs/screenshots/CTL-946, Light and Dusk, portrait (412 x 915) and landscape
 * (915 x 412): the phone home with the NEW tile, the Crops and Fish pages, a found and a not-found entry, the
 * first-find panel and the set-complete card. Placeholder art only.
 */
class CollectionScreenshotTest {
    private val out = File(designRepoRoot(), "docs/screenshots/CTL-946").apply { mkdirs() }

    private val fish = collectionEntries(CollectionSet.FISH)
    private val crops = collectionEntries(CollectionSet.CROPS)

    private fun player(): Player = state().players.first { it.human }

    private fun state(): GameState {
        val start = GameState.newSolo(seed = 1, role = Role.FARMER).copy(date = GameDate(12))
        val qualities = listOf(Quality.SILVER, Quality.GOLD, Quality.NORMAL, Quality.NORMAL, Quality.SILVER)
        val book = crops.take(4).mapIndexed { i, id -> id to BookEntry(9, qualities[i], 120L) }.toMap() +
            fish.take(3).mapIndexed { i, id -> id to BookEntry(10, qualities[i], 6L) }.toMap()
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

    private fun layout(portrait: Boolean) = if (portrait) SheetLayout.Bottom else SheetLayout.Side

    private fun app(view: BookView): PhoneSheet.CollectionApp {
        val state = state()
        return PhoneSheet.CollectionApp(state.phoneBook(state.players.first { it.human }, view))
    }

    private fun page(name: String, view: BookView) {
        val sheet = app(view)
        shot(name) { portrait -> Backdrop { PhoneSheetView(sheet, layout = layout(portrait)) {} } }
    }

    @Test
    fun home() {
        val state = state()
        val home = state.phoneHome(player(), unread = false, guideUnread = false, bookUnread = true)
        shot("home") { portrait -> Backdrop { PhoneSheetView(PhoneSheet.Home(home), layout = layout(portrait)) {} } }
    }

    @Test
    fun cropsPage() = page("page", BookView(CollectionSet.CROPS))

    @Test
    fun fishPage() = page("fish-page", BookView(CollectionSet.FISH))

    @Test
    fun foundEntry() = page("entry", BookView(CollectionSet.CROPS, open = crops.first()))

    @Test
    fun notFoundEntry() = page("not-found", BookView(CollectionSet.FISH, open = fish.last()))

    @Test
    fun firstFind() {
        val id = fish[3]
        val card = firstFindCard(NewFind(id, CollectionSet.FISH, Quality.SILVER), CollectionProgress(4, 7, 0))
        shot("first-find") {
            Backdrop {
                FirstFindPanel(FirstFindUi(id, CollectionSet.FISH, card), Atlas.Placeholder, {}, Modifier.padding(8.dp))
            }
        }
    }

    @Test
    fun setComplete() {
        val card = setCompleteUi(CollectionSet.CROPS, Tunables().collection)
        shot("set-complete") { Backdrop { SetCompletePanel(card, {}, Modifier.padding(8.dp)) } }
    }
}
