package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.creativegrpcx.cutetownlife.core.designsystem.AdaptiveSheet
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.PixelButton
import com.creativegrpcx.cutetownlife.core.designsystem.PixelPanel
import com.creativegrpcx.cutetownlife.core.designsystem.PixelProgressBar
import com.creativegrpcx.cutetownlife.core.designsystem.PixelTabs
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing

/**
 * The cooperative's bank window (CTL-812, D-205): the hours line under the tabs **Save · Withdraw · Loan**, the cash
 * and savings lines, then the tab's part: the amount, its chips, the "after" lines, the warning about tonight's bills
 * and **Deposit** / **Withdraw**; or the loan's limit, sizes, cost and **Borrow** (a running loan shows its progress).
 */
@Composable
internal fun BankSheetView(sheet: BankSheet, onAction: (WorldAction) -> Unit) {
    val colors = CuteTown.colors
    AdaptiveSheet(
        title = "Bank",
        onDismiss = { onAction(WorldAction.CloseSheet) },
        modifier = Modifier.testTag(BANK_SHEET_TAG),
        tabs = {
            PixelTabs(
                BankTab.entries.map { it.label },
                sheet.tab.ordinal,
                { onAction(WorldAction.ChooseBankTab(BankTab.entries[it])) },
            )
        },
    ) {
        PixelText(sheet.hours, style = CuteTown.type.label, color = sheet.tone.color())
        if (sheet.money != null) {
            PixelText(sheet.cash)
            PixelText(sheet.savings)
            BankMoneyPart(sheet.money, sheet.tab, sheet.canUse, onAction)
        }
        if (sheet.loan != null) {
            PixelText(sheet.loan.credit)
            sheet.loan.debt?.let { PixelText(it, color = colors.statusWarning) }
            sheet.loan.running?.let { LoanRunningPart(it) }
            sheet.loan.offer?.let { LoanOfferPart(it, sheet.canUse, onAction) }
        }
    }
}

@Composable
private fun BankMoneyPart(money: BankMoney, tab: BankTab, canUse: Boolean, onAction: (WorldAction) -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(scale.dp(2))) {
            PixelButton(
                "-${money.step}",
                { onAction(WorldAction.SetBankAmount((money.amount - money.step).coerceAtLeast(1))) },
                enabled = canUse && money.amount > 1,
                contentDescription = "Less",
            )
            PixelText(money.label, Modifier.weight(1f).padding(horizontal = scale.dp(Spacing.Space1)))
            PixelButton(
                "+${money.step}",
                { onAction(WorldAction.SetBankAmount((money.amount + money.step).coerceAtMost(money.max))) },
                enabled = canUse && money.amount < money.max,
                contentDescription = "More",
            )
        }
        Chips(money.chips, canUse, onAction)
        PixelText(money.cashAfter, style = CuteTown.type.label, color = colors.textSecondary)
        PixelText(money.savingsAfter, style = CuteTown.type.label, color = colors.textSecondary)
        money.warning?.let { PixelText(it, style = CuteTown.type.label, color = colors.statusWarning) }
        PixelText(money.cost, style = CuteTown.type.label, color = colors.textSecondary)
        PixelButton(
            money.button,
            { onAction(if (tab == BankTab.Save) WorldAction.Deposit else WorldAction.Withdraw) },
            Modifier.fillMaxWidth(),
            enabled = canUse,
        )
    }
}

@Composable
private fun LoanRunningPart(running: LoanRunning) {
    val scale = CuteTown.scale
    PixelPanel(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
            PixelText(running.progress)
            PixelText(running.payment, style = CuteTown.type.label, color = CuteTown.colors.textSecondary)
            PixelProgressBar(running.fraction, running.progress, Modifier.fillMaxWidth())
            PixelText(running.note, style = CuteTown.type.label, color = CuteTown.colors.textSecondary)
        }
    }
}

@Composable
private fun LoanOfferPart(offer: LoanOffer, canUse: Boolean, onAction: (WorldAction) -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
        PixelText(offer.limit)
        offer.creditNote?.let { PixelText(it, style = CuteTown.type.label, color = colors.statusWarning) }
        Chips(offer.chips, canUse, onAction)
        PixelText(offer.payment)
        PixelText(offer.total)
        PixelText(offer.interest, style = CuteTown.type.label, color = colors.textSecondary)
        PixelText(offer.terms, style = CuteTown.type.label, color = colors.textSecondary)
        PixelText(offer.cost, style = CuteTown.type.label, color = colors.textSecondary)
        PixelButton(offer.button, { onAction(WorldAction.TakeLoan) }, Modifier.fillMaxWidth(), enabled = canUse)
    }
}

/** A row of quick amounts; the chosen one is highlighted. */
@Composable
private fun Chips(chips: List<BankChip>, enabled: Boolean, onAction: (WorldAction) -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    Row(horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
        chips.forEach { chip ->
            Row(
                Modifier
                    .background(if (chip.selected) colors.selectedFill else colors.insetFill)
                    .border(scale.dp(1), if (chip.selected) colors.selectedBorder else colors.insetBorder)
                    .semantics { contentDescription = chip.label }
                    .clickable(enabled = enabled, role = Role.Button) {
                        onAction(WorldAction.SetBankAmount(chip.amount))
                    }
                    .padding(horizontal = scale.dp(Spacing.Space2), vertical = scale.dp(Spacing.Space1)),
            ) {
                PixelText(chip.label, color = if (enabled) colors.textPrimary else colors.textDisabled)
            }
        }
    }
}

/** The bank window's sheet node (UI tests). */
const val BANK_SHEET_TAG = "bank-sheet"
