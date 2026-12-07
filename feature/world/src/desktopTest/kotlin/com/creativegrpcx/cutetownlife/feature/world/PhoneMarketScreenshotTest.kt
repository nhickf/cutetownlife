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
import com.creativegrpcx.cutetownlife.core.designsystem.SheetLayout
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.BoardOrder
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.OrderSide
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import com.creativegrpcx.cutetownlife.core.sim.wholesaleMiddle
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat

/**
 * Renders the Market board app (CTL-825, D-302) to docs/screenshots/CTL-825, no atlas: the Prices tab (one good up,
 * one down, one flat, a 7-day history each), one good's large chart, and the Orders tab, in portrait, and the Prices
 * tab in landscape (the side panel), as the other phone apps do.
 */
class PhoneMarketScreenshotTest {
    private val out = File(repoRoot(), "docs/screenshots/CTL-825").apply { mkdirs() }

    private fun repoRoot(): File {
        System.getProperty("repoRoot")?.let { return File(it) }
        var dir: File? = File("").absoluteFile
        while (dir != null && !File(dir, "docs/plan").exists()) dir = dir.parentFile
        return dir ?: File("").absoluteFile
    }

    private fun shot(name: String, width: Int = 412, height: Int = 915, content: @Composable () -> Unit) {
        val png = ImageComposeScene(width = width, height = height, density = Density(1f)) {
            CuteTownTheme { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) { content() } }
        }.use { it.render().encodeToData(EncodedImageFormat.PNG)!!.bytes }
        val file = File(out, "$name.png")
        file.writeBytes(png)
        assertTrue(file.length() > 0)
    }

    /** Day 9 of Dry, with the goods' 7-day histories set: the first rose, the second fell, the third is flat. */
    private fun market(): Triple<GameState, Player, List<String>> {
        val solo = GameState.newSolo(seed = 1, role = Role.FARMER)
        val base = solo.copy(
            date = GameDate(9),
            players = solo.players.map { if (it.human) it.copy(clock = Clock.at(6, 10)) else it },
        )
        val ids = base.priceRows().map { it.itemId }
        assertTrue(ids.size >= 6)
        // Offsets from today's middle, oldest first; the last is today (0), the one before it yesterday.
        val shapes = listOf(
            listOf(-0.10, -0.04, 0.06, -0.08, 0.02, -0.12),
            listOf(0.15, 0.08, -0.05, 0.10, 0.18, 0.12),
            listOf(0.05, -0.07, 0.09, -0.03, 0.04, 0.0),
            listOf(-0.06, 0.03, 0.11, 0.05, -0.02, 0.04),
            listOf(0.12, 0.02, -0.09, -0.04, 0.07, -0.05),
            listOf(-0.03, 0.08, 0.01, 0.13, -0.08, 0.02),
        )
        val history = ids.mapIndexed { i, id ->
            val today = base.wholesaleMiddle(id)
            val shape = shapes[i % shapes.size]
            id to shape.map { (today * (1 + it)).toLong().coerceAtLeast(1) } + today
        }.toMap()
        val state = base.copy(middleHistory = history)
        return Triple(state, state.players.first { it.human }, ids)
    }

    private fun prices(selected: String? = null): PhoneMarket {
        val (state, player, ids) = market()
        val market = state.phoneMarket(player, PhoneMarketTab.Prices, selected)
        assertEquals(PriceMove.Up, market.rows.first { it.itemId == ids[0] }.move)
        assertEquals(PriceMove.Down, market.rows.first { it.itemId == ids[1] }.move)
        assertEquals(PriceMove.Flat, market.rows.first { it.itemId == ids[2] }.move)
        return market
    }

    @Test
    fun rendersThePricesPortrait() {
        // All 13 goods don't fit a 915 dp phone and the sheet scrolls, which a still image can't show: a mixed
        // handful (up, down, flat) keeps the locked forecast row in view.
        val all = prices()
        val market = all.copy(rows = all.rows.take(4) + all.rows.drop(5).take(1) + all.rows.drop(7).take(2))
        shot("market-prices") { PhoneSheetView(PhoneSheet.MarketApp(market), layout = SheetLayout.Bottom) {} }
    }

    @Test
    fun rendersTheLargeChart() {
        val (_, _, ids) = market()
        val market = prices(selected = ids[0])
        assertTrue(market.selected != null)
        shot("market-chart") { PhoneSheetView(PhoneSheet.MarketApp(market), layout = SheetLayout.Bottom) {} }
    }

    @Test
    fun rendersTheOrdersPortrait() {
        val (state, player, _) = market()
        val neighbor = state.players.first { !it.human }
        val orders = state.copy(
            board = listOf(
                BoardOrder(1, neighbor.id, OrderSide.SELL, "tomato", 20, 60, lastDay = 12),
                BoardOrder(2, neighbor.id, OrderSide.BUY, "cabbage", 10, 45, lastDay = 11),
                BoardOrder(3, player.id, OrderSide.SELL, "corn", 15, 30, lastDay = 15),
            ),
        )
        val market = orders.phoneMarket(player, PhoneMarketTab.Orders, selected = null)
        assertEquals(3, market.orders.size)
        shot("market-orders") { PhoneSheetView(PhoneSheet.MarketApp(market), layout = SheetLayout.Bottom) {} }
    }

    @Test
    fun rendersThePricesLandscape() {
        val market = prices()
        shot("market-prices-landscape", width = 1280, height = 800) {
            PhoneSheetView(PhoneSheet.MarketApp(market), layout = SheetLayout.Side) {}
        }
    }
}
