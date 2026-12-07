package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.creativegrpcx.cutetownlife.core.designsystem.AdaptiveSheet
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.PanelStyle
import com.creativegrpcx.cutetownlife.core.designsystem.PixelButton
import com.creativegrpcx.cutetownlife.core.designsystem.PixelPanel
import com.creativegrpcx.cutetownlife.core.designsystem.PixelProgressBar
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.SheetLayout
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing

/** Test tag of the missed-payment card on the Bank app. */
internal const val BANK_MISSED_TAG = "phone:bank:missed"

/**
 * The phone's Bank app (CTL-827, D-205) in its sheet, with Back to the home: read only. [layout] forces one sheet
 * layout, for the headless screenshots.
 */
@Composable
internal fun PhoneBankSheetView(bank: PhoneBank, layout: SheetLayout? = null, onAction: (WorldAction) -> Unit) {
    AdaptiveSheet(
        title = "Bank",
        onDismiss = { onAction(WorldAction.CloseSheet) },
        modifier = Modifier.testTag(PHONE_SHEET_TAG),
        layout = layout,
        tabs = { PixelButton("Back", { onAction(WorldAction.PhoneBackToHome) }, contentDescription = "Back") },
    ) {
        PhoneBankView(bank)
    }
}

/** The app's content, from a pure model: the missed card first, then money, interest, the loan, credit and debt. */
@Composable
internal fun PhoneBankView(bank: PhoneBank) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    bank.missed?.let { MissedCard(it) }
    PixelText(bank.cash)
    PixelText(bank.savings)
    PixelText(bank.interest, style = CuteTown.type.label, color = colors.textSecondary)
    PixelText(bank.interestSoFar, style = CuteTown.type.label)
    PixelPanel(Modifier.fillMaxWidth(), style = PanelStyle.Inset) {
        Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
            val loan = bank.loan
            if (loan != null) {
                PixelText(loan.amount)
                PixelText(loan.payment, style = CuteTown.type.label, color = colors.textSecondary)
                PixelProgressBar(loan.fraction, loan.paid, Modifier.fillMaxWidth())
                PixelText(loan.paid, style = CuteTown.type.label, color = colors.textSecondary)
                PixelText(loan.left)
            }
            bank.noLoan?.let { PixelText(it, color = colors.textSecondary) }
        }
    }
    PixelText(
        bank.credit,
        color = when (bank.creditTone) {
            Tone.Info -> colors.textPrimary
            else -> bank.creditTone.color()
        },
    )
    PixelText(bank.debt, color = if (bank.debtRed) colors.statusDanger else colors.textSecondary)
    Row(horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
        PixelButton("Deposit", {}, Modifier.weight(1f), enabled = false)
        PixelButton("Withdraw", {}, Modifier.weight(1f), enabled = false)
    }
    PixelText(bank.counter, style = CuteTown.type.label, color = colors.textSecondary)
}

@Composable
private fun MissedCard(card: MissedPaymentCard) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    Column(
        Modifier
            .fillMaxWidth()
            .testTag(BANK_MISSED_TAG)
            .background(colors.insetFill)
            .border(scale.dp(1), colors.statusDanger)
            .padding(scale.dp(Spacing.Space2)),
        verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
    ) {
        PixelText(card.title, color = colors.statusDanger)
        card.lines.forEach { PixelText(it, style = CuteTown.type.label) }
        PixelText(card.note, style = CuteTown.type.label, color = colors.statusDanger)
    }
}
