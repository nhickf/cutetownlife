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
import com.creativegrpcx.cutetownlife.core.sim.Contract
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.OrderSide
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import com.creativegrpcx.cutetownlife.core.sim.wholesaleMidPrice
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat

/**
 * Renders the board's supply contracts (CTL-826) to docs/screenshots/CTL-826, no atlas, on the engine's real state: a
 * farmer at 09:00 with ₱1,200 and tomatoes, two open offers from the neighbors (a vendor wants tomato, a butcher wants
 * corn), the Offer a contract form, and Mine with a signed contract delivering tonight and an offer of its own.
 */
class BoardContractsScreenshotTest {
    private val out = File(System.getProperty("screenshotsOut") ?: "build/screenshots", "CTL-826").apply { mkdirs() }

    private fun shot(name: String, width: Int = 412, height: Int = 915, content: @Composable () -> Unit) {
        val png = ImageComposeScene(width = width, height = height, density = Density(1f)) {
            CuteTownTheme { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) { content() } }
        }.use { it.render().encodeToData(EncodedImageFormat.PNG)!!.bytes }
        val file = File(out, "$name.png")
        file.writeBytes(png)
        assertTrue(file.length() > 0)
    }

    private val GameState.human: Player get() = players.first { it.human }

    private fun GameState.idOf(role: Role): String = players.first { !it.human && it.role == role }.id

    private fun farmer(): GameState {
        val start = GameState.newSolo(seed = 1, role = Role.FARMER)
        val vendor = start.idOf(Role.VENDOR)
        val butcher = start.idOf(Role.BUTCHER)
        val human = start.players.first { it.human }.id
        val tomato = start.wholesaleMidPrice(vendor, ItemIds.TOMATO)
        val corn = start.wholesaleMidPrice(butcher, ItemIds.CORN)
        val day = start.date.day
        val contracts = listOf(
            Contract(1, vendor, OrderSide.BUY, ItemIds.TOMATO, 10, tomato, 14, startsIn = 3, offeredOn = day),
            Contract(2, butcher, OrderSide.BUY, ItemIds.CORN, 4, corn, 7, startsIn = 5, offeredOn = day, to = human),
            Contract(
                3, vendor, OrderSide.BUY, ItemIds.TOMATO, 6, tomato, 7, startsIn = 1, offeredOn = day - 1,
                signedBy = human, firstDay = day, delivered = 0,
            ),
            Contract(4, human, OrderSide.SELL, ItemIds.CABBAGE, 5, 30, 14, startsIn = 3, offeredOn = day),
        )
        return start.copy(
            players = start.players.map {
                if (!it.human) return@map it
                it.copy(
                    clock = Clock.at(9, 0),
                    cash = 1_200,
                    inventory = it.inventory.add(ItemIds.TOMATO, 4, start.date),
                )
            },
            contracts = contracts,
            nextContractId = 5,
        )
    }

    @Test
    fun rendersOpenOffers() {
        val state = farmer()
        val view = BoardView(tab = BoardTab.Contracts, contracts = ContractsView(parts = mapOf(1 to 6L)))
        val sheet = state.boardSheet(state.human, view)
        assertEquals(2, sheet.contracts?.offers?.size)
        shot("board-contracts") { BoardSheetView(sheet) {} }
        shot("board-contracts-landscape", width = 915, height = 412) { BoardSheetView(sheet) {} }
    }

    @Test
    fun rendersOfferForm() {
        val state = farmer()
        val form = OfferForm(side = OrderSide.SELL, itemId = ItemIds.TOMATO, kgPerDay = 8, nights = 14, startsIn = 3)
        val view = BoardView(tab = BoardTab.Contracts, contracts = ContractsView(offering = true, form = form))
        val sheet = state.boardSheet(state.human, view)
        assertTrue(sheet.contracts?.form?.enabled == true)
        shot("board-contracts-offer") { BoardSheetView(sheet) {} }
    }

    @Test
    fun rendersMineWithAContract() {
        val state = farmer()
        val sheet = state.boardSheet(state.human, BoardView(tab = BoardTab.Mine))
        assertEquals(2, sheet.myContracts.size)
        assertTrue(sheet.myContracts.first().short, "4 kg in the bag for 6 tonight")
        shot("board-contracts-mine") { BoardSheetView(sheet) {} }
    }
}
