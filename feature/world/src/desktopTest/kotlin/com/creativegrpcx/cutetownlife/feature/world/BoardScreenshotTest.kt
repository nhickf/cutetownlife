package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.creativegrpcx.cutetownlife.core.designsystem.ConfirmDialog
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.OrderSide
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.PlayerAction
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import com.creativegrpcx.cutetownlife.core.sim.reduce
import com.creativegrpcx.cutetownlife.core.sim.wholesaleMidPrice
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat

/**
 * Renders the marketplace board (CTL-823, D-302) to docs/screenshots/CTL-823, no atlas, on the engine's real state:
 * a farmer at 09:00 with neighbors' sell and buy orders (Orders, portrait and landscape; the Selling chip), and the
 * farmer's own orders under Mine with the Take down question.
 */
class BoardScreenshotTest {
    private val out = File(System.getProperty("screenshotsOut") ?: "build/screenshots", "CTL-823").apply { mkdirs() }

    private fun shot(name: String, width: Int = 412, height: Int = 915, content: @Composable () -> Unit) {
        val png = ImageComposeScene(width = width, height = height, density = Density(1f)) {
            CuteTownTheme { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) { content() } }
        }.use { it.render().encodeToData(EncodedImageFormat.PNG)!!.bytes }
        val file = File(out, "$name.png")
        file.writeBytes(png)
        assertTrue(file.length() > 0)
    }

    private val GameState.human: Player get() = players.first { it.human }

    /** [id] posts [quantity] of [itemId] on [side] at the midpoint + [above], for [days] days. */
    private fun GameState.posts(
        id: String,
        side: OrderSide,
        itemId: String,
        quantity: Long,
        above: Long = 0,
        days: Int = 3,
    ): GameState {
        val stocked = copy(
            players = players.map { p ->
                if (p.id != id ||
                    side == OrderSide.BUY
                ) {
                    p
                } else {
                    p.copy(inventory = p.inventory.add(itemId, quantity, date))
                }
            },
        )
        val price = stocked.wholesaleMidPrice(id, itemId) + above
        val outcome = reduce(stocked, PlayerAction(id, Action.PostOrder(itemId, quantity, price, days, side)))
        assertNull(outcome.rejection, "$id posts $itemId")
        return outcome.state
    }

    /** A farmer at 09:00 with ₱1,200 and 6 kg of cabbage, and the neighbors' morning orders on the board. */
    private fun board(): GameState {
        val start = GameState.newSolo(seed = 1, role = Role.FARMER)
        val id = { role: Role -> start.players.first { !it.human && it.role == role }.id }
        val withHuman = start.copy(
            players = start.players.map {
                if (it.human) {
                    it.copy(
                        clock = Clock.at(9, 0),
                        cash = 1_200,
                        inventory = it.inventory.add(ItemIds.CABBAGE, 6, start.date),
                    )
                } else {
                    it.copy(cash = it.cash + 10_000)
                }
            },
        )
        return withHuman
            .posts(id(Role.FISHER), OrderSide.SELL, ItemIds.TILAPIA, 20, above = -2)
            .posts(id(Role.BUTCHER), OrderSide.SELL, ItemIds.EGG, 12, days = 1)
            .posts(id(Role.VENDOR), OrderSide.BUY, ItemIds.CABBAGE, 10, above = 3)
            .posts(id(Role.VENDOR), OrderSide.BUY, ItemIds.TOMATO, 15, days = 7)
    }

    @Test
    fun rendersOrders() {
        val state = board()
        val sheet = state.boardSheet(state.human, BoardView())
        assertEquals(4, sheet.orders.size)
        shot("board-orders") { BoardSheetView(sheet) {} }
        shot("board-orders-landscape", width = 915, height = 412) { BoardSheetView(sheet) {} }
        val selling = state.boardSheet(state.human, BoardView(filter = BoardFilter.Selling))
        shot("board-orders-selling") { BoardSheetView(selling) {} }
    }

    @Test
    fun rendersMine() {
        val state = board()
            .posts("p1", OrderSide.SELL, ItemIds.CABBAGE, 6, above = 2)
            .posts("p1", OrderSide.BUY, ItemIds.RICE, 5, days = 7)
        val sheet = state.boardSheet(state.human, BoardView(tab = BoardTab.Mine))
        assertEquals(2, sheet.mine.size)
        shot("board-mine") { BoardSheetView(sheet) {} }
        val ask = state.takeDownUi(state.board.first { it.playerId == "p1" })
        shot("board-take-down") {
            BoardSheetView(sheet) {}
            ConfirmDialog(
                title = ask.title,
                message = ask.message,
                confirmLabel = "Take down",
                onConfirm = {},
                onDismiss = {},
                dismissLabel = "Keep it up",
            )
        }
    }
}
