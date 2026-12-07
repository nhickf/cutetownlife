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
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Loan
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import java.io.File
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat

/**
 * Renders the phone's Bank app (CTL-827, D-205) to docs/screenshots/CTL-827, no atlas: the Bank with a loan running,
 * the morning after a missed payment (the red card, debt and credit), in portrait, and the loan in landscape.
 */
class PhoneBankScreenshotTest {
    private val out = File(repoRoot(), "docs/screenshots/CTL-827").apply { mkdirs() }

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

    /** Rainy 9 (day 37) at 7:20, the human changed by [change]. */
    private fun world(change: (Player) -> Player): Pair<GameState, Player> {
        val solo = GameState.newSolo(seed = 1, role = Role.FARMER)
        val state = solo.copy(
            date = GameDate(37),
            players = solo.players.map { if (it.human) change(it.copy(clock = Clock.at(7, 20))) else it },
        )
        return state to state.players.first { it.human }
    }

    private fun withLoan(): PhoneBank {
        val (state, player) = world {
            it.copy(cash = 2_340, savings = 1_500, lowestSavings = 1_200, loan = Loan(5_000, 188, 19, 28))
        }
        return state.phoneBank(player, missed = null).also { assertNotNull(it.loan) }
    }

    @Test
    fun rendersTheBankWithALoan() {
        val bank = withLoan()
        shot("bank-loan") { PhoneSheetView(PhoneSheet.BankApp(bank), layout = SheetLayout.Bottom) {} }
    }

    @Test
    fun rendersTheMissedPaymentMorning() {
        val (state, player) = world {
            it.copy(
                cash = 0,
                savings = 0,
                debt = 188,
                creditScore = 9,
                loan = Loan(5_000, 188, 18, 28, missedAny = true),
            )
        }
        val bank = state.phoneBank(player, MissedPayment(day = 37, payment = 188, scoreBefore = 10))
        assertNotNull(bank.missed)
        shot("bank-missed-payment") { PhoneSheetView(PhoneSheet.BankApp(bank), layout = SheetLayout.Bottom) {} }
    }

    @Test
    fun rendersTheBankLandscape() {
        val bank = withLoan()
        shot("bank-loan-landscape", width = 915, height = 412) {
            PhoneSheetView(PhoneSheet.BankApp(bank), layout = SheetLayout.Side) {}
        }
    }
}
