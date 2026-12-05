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
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.PlayerAction
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import com.creativegrpcx.cutetownlife.core.sim.reduce
import java.io.File
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat

/**
 * Renders the cooperative's bank window (CTL-812, D-205) to docs/screenshots/CTL-812, no atlas, on the engine's real
 * state: a vendor at 09:00 on the Save tab (portrait and landscape), the Loan tab's offer, and a loan running.
 */
class BankScreenshotTest {
    private val out = File(System.getProperty("screenshotsOut") ?: "build/screenshots", "CTL-812").apply { mkdirs() }

    private fun shot(name: String, width: Int = 412, height: Int = 915, content: @Composable () -> Unit) {
        val png = ImageComposeScene(width = width, height = height, density = Density(1f)) {
            CuteTownTheme { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) { content() } }
        }.use { it.render().encodeToData(EncodedImageFormat.PNG)!!.bytes }
        val file = File(out, "$name.png")
        file.writeBytes(png)
        assertTrue(file.length() > 0)
    }

    private fun vendor(change: (Player) -> Player = { it }): GameState {
        val state = GameState.newSolo(seed = 1, role = Role.VENDOR)
        val human = change(state.players.first { it.human }.copy(clock = Clock.at(9, 0), cash = 2_400))
        return state.copy(players = state.players.map { if (it.id == human.id) human else it })
    }

    private val GameState.human: Player get() = players.first { it.human }

    @Test
    fun rendersSave() {
        val state = vendor()
        val sheet = state.bankSheet(state.human, BankTab.Save, 1_500)
        assertNotNull(sheet.money)
        shot("bank-save") { BankSheetView(sheet) {} }
        shot("bank-save-landscape", width = 915, height = 412) { BankSheetView(sheet) {} }
    }

    @Test
    fun rendersTheLoanOffer() {
        val state = vendor()
        val sheet = state.bankSheet(state.human, BankTab.Loan, null)
        assertNotNull(sheet.loan?.offer)
        shot("bank-loan") { BankSheetView(sheet) {} }
    }

    @Test
    fun rendersARunningLoan() {
        val before = vendor()
        val outcome = reduce(before, PlayerAction(before.human.id, Action.TakeLoan(5_000)))
        assertNull(outcome.rejection)
        // Nine payments made, as the frame shows.
        val state = outcome.state.copy(
            players = outcome.state.players.map { p ->
                if (p.human) p.copy(loan = p.loan!!.copy(paymentsLeft = 19)) else p
            },
        )
        val sheet = state.bankSheet(state.human, BankTab.Loan, null)
        assertNotNull(sheet.loan?.running)
        shot("bank-loan-running") { BankSheetView(sheet) {} }
    }
}
