package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.OrderSide
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Quality
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat

/**
 * Renders the board's Post tab (CTL-824, D-302) to docs/screenshots/CTL-824, no atlas, on the engine's real state: a
 * farmer at 09:00 with ₱1,200, tomatoes (some silver) and cabbage in the bag. I sell (portrait and landscape) and I want.
 */
class BoardPostScreenshotTest {
    private val out = File(System.getProperty("screenshotsOut") ?: "build/screenshots", "CTL-824").apply { mkdirs() }

    private fun shot(name: String, width: Int = 412, height: Int = 915, content: @Composable () -> Unit) {
        val png = ImageComposeScene(width = width, height = height, density = Density(1f)) {
            CuteTownTheme { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) { content() } }
        }.use { it.render().encodeToData(EncodedImageFormat.PNG)!!.bytes }
        val file = File(out, "$name.png")
        file.writeBytes(png)
        assertTrue(file.length() > 0)
    }

    private val GameState.human: Player get() = players.first { it.human }

    private fun farmer(): GameState {
        val start = GameState.newSolo(seed = 1, role = Role.FARMER)
        return start.copy(
            players = start.players.map {
                if (!it.human) return@map it
                it.copy(
                    clock = Clock.at(9, 0),
                    cash = 1_200,
                    inventory = it.inventory
                        .add(ItemIds.TOMATO, 14, start.date)
                        .add(ItemIds.TOMATO, 4, start.date, Quality.SILVER)
                        .add(ItemIds.CABBAGE, 6, start.date),
                )
            },
        )
    }

    @Test
    fun rendersISell() {
        val state = farmer()
        val form = PostForm(itemId = ItemIds.TOMATO, quantity = 10)
        val sheet = state.boardSheet(state.human, BoardView(tab = BoardTab.Post, post = form))
        val post = sheet.post!!
        assertEquals(10, post.quantity)
        assertTrue(post.enabled)
        shot("board-post-sell") { BoardSheetView(sheet) {} }
        shot("board-post-sell-landscape", width = 915, height = 412) { BoardSheetView(sheet) {} }
    }

    @Test
    fun rendersIWant() {
        val state = farmer()
        val form = PostForm(side = OrderSide.BUY, itemId = ItemIds.RICE, quantity = 15, days = 7)
        val sheet = state.boardSheet(state.human, BoardView(tab = BoardTab.Post, post = form))
        assertEquals(OrderSide.BUY, sheet.post?.side)
        shot("board-post-want") { BoardSheetView(sheet) {} }
    }
}
