package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.PixelButton
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.QuantityStepper
import com.creativegrpcx.cutetownlife.core.designsystem.SegmentedChoice
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing
import com.creativegrpcx.cutetownlife.core.sim.OrderSide

/** A card on the board: inset fill and border, the content spaced by an art px. */
@Composable
private fun BoardCard(content: @Composable ColumnScope.() -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    Column(
        Modifier
            .fillMaxWidth()
            .background(colors.insetFill)
            .border(scale.dp(1), colors.insetBorder)
            .padding(scale.dp(Spacing.Space1)),
        verticalArrangement = Arrangement.spacedBy(scale.dp(1)),
        content = content,
    )
}

/** A secondary line on a card. */
@Composable
private fun Note(text: String) = PixelText(text, style = CuteTown.type.label, color = CuteTown.colors.textSecondary)

/** A warning line on a card. */
@Composable
private fun Warn(text: String) = PixelText(text, style = CuteTown.type.label, color = CuteTown.colors.statusWarning)

/**
 * The board's Contracts tab (CTL-826): the slots line, **Offer a contract**, and a card per open offer with its Sign
 * stepper; or the Offer a contract form in their place.
 */
@Composable
internal fun ContractsTabView(tab: ContractsTab, onAction: (WorldAction) -> Unit) {
    val form = tab.form
    if (form != null) {
        OfferFormView(form, onAction)
        return
    }
    Note(tab.slots)
    PixelButton(
        tab.offerButton,
        { onAction(WorldAction.OpenContractForm(true)) },
        Modifier.fillMaxWidth(),
        enabled = tab.offerEnabled,
    )
    tab.offerWhy?.let { Warn(it) }
    tab.offers.forEach { ContractOfferView(it, onAction) }
    tab.empty?.let { Note(it) }
}

/** One open offer: what, who, terms, first delivery, fee and penalty, the kg a night stepper and **Sign**. */
@Composable
private fun ContractOfferView(card: ContractOfferCard, onAction: (WorldAction) -> Unit) = BoardCard {
    PixelText(card.title)
    Note(card.who)
    Note(card.terms)
    Note(card.starts)
    Note(card.fee)
    Note(card.penalty)
    card.why?.let { Warn(it) }
    if (card.min < card.max) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PixelText("A night", Modifier.weight(1f))
            QuantityStepper(
                value = card.amount.toInt(),
                onValueChange = { onAction(WorldAction.SetContractPart(card.contractId, it.toLong())) },
                min = card.min.toInt(),
                max = card.max.toInt(),
                label = "Kg a night",
            )
        }
    }
    card.part?.let { Note(it) }
    PixelButton(
        card.button,
        { onAction(WorldAction.SignContract(card.contractId)) },
        Modifier.fillMaxWidth(),
        enabled = card.enabled,
    )
}

/** A stepper row on the offer form. */
@Composable
private fun StepperRow(label: String, value: Long, min: Long, max: Long, onChange: (Long) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        PixelText(label, Modifier.weight(1f))
        QuantityStepper(
            value = value.toInt(),
            onValueChange = { onChange(it.toLong()) },
            min = min.toInt(),
            max = max.toInt(),
            label = label,
        )
    }
}

/**
 * The Offer a contract form (CTL-826): I buy / I deliver, the good, kg a night, the price in the board's band, the
 * nights, the days to the first delivery, what it comes to, the fee and penalty, **Offer contract**, and the way back.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OfferFormView(sheet: OfferSheet, onAction: (WorldAction) -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    val form = sheet.form
    val change = { f: OfferForm -> onAction(WorldAction.ChangeOffer(f)) }
    PixelButton("Back to offers", { onAction(WorldAction.OpenContractForm(false)) }, Modifier.fillMaxWidth())
    SegmentedChoice(
        options = listOf(OrderSide.BUY, OrderSide.SELL),
        selected = form.side,
        onSelect = { change(form.copy(side = it)) },
        label = { if (it == OrderSide.BUY) "I buy" else "I deliver" },
        contentDescription = "Offer to",
    )
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
        verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
    ) {
        sheet.goods.forEach { row ->
            Box(
                Modifier
                    .background(if (row.selected) colors.selectedFill else colors.insetFill)
                    .border(scale.dp(1), if (row.selected) colors.selectedBorder else colors.insetBorder)
                    .clickable(role = Role.RadioButton) { change(form.copy(itemId = row.itemId, price = null)) }
                    .semantics(mergeDescendants = true) {
                        contentDescription = "${row.name}, ${row.line}"
                        selected = row.selected
                    }
                    .padding(horizontal = scale.dp(Spacing.Space1), vertical = scale.dp(1)),
            ) {
                PixelText(row.name)
            }
        }
    }
    sheet.goods.firstOrNull { it.selected }?.let { Note("${it.name}: ${it.line}") }
    BoardCard {
        StepperRow("${sheet.unit} a night", sheet.kgPerDay, 1, sheet.maxKg) { change(form.copy(kgPerDay = it)) }
        StepperRow("Price ₱ a ${sheet.unit}", sheet.price, sheet.minPrice, sheet.maxPrice) {
            change(form.copy(price = it))
        }
        Note(sheet.band)
        StepperRow("Nights", sheet.nights.toLong(), sheet.minNights.toLong(), sheet.maxNights.toLong()) {
            change(form.copy(nights = it.toInt()))
        }
        StepperRow("Starts in (days)", sheet.startsIn.toLong(), 1, sheet.maxStartsIn.toLong()) {
            change(form.copy(startsIn = it.toInt()))
        }
        Note(sheet.starts)
        PixelText(sheet.total)
        Note(sheet.fee)
        Note(sheet.penalty)
        sheet.warning?.let { Warn(it) }
        sheet.why?.let { Warn(it) }
        PixelButton(
            sheet.button,
            { onAction(WorldAction.OfferBoardContract) },
            Modifier.fillMaxWidth(),
            enabled = sheet.enabled,
        )
        Note(sheet.note)
    }
}

/** One of the player's contracts on Mine: what, its lines, tonight's delivery and **Cancel**. */
@Composable
internal fun MyContractView(card: MyContractCard, onAction: (WorldAction) -> Unit) = BoardCard {
    PixelText(card.title)
    card.lines.forEach { Note(it) }
    card.tonight?.let { if (card.short) Warn(it) else PixelText(it) }
    card.cancelWhy?.let { Note(it) }
    PixelButton(
        "Cancel",
        { onAction(WorldAction.CancelBoardContract(card.contractId)) },
        Modifier.fillMaxWidth(),
        enabled = card.cancelEnabled,
    )
}
