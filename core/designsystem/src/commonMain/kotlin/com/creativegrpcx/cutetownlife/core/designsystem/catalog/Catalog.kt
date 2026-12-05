package com.creativegrpcx.cutetownlife.core.designsystem.catalog

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import com.creativegrpcx.cutetownlife.core.designsystem.AdaptiveSheet
import com.creativegrpcx.cutetownlife.core.designsystem.ButtonVisual
import com.creativegrpcx.cutetownlife.core.designsystem.ControlState
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import com.creativegrpcx.cutetownlife.core.designsystem.GaugeLevel
import com.creativegrpcx.cutetownlife.core.designsystem.ItemSlotVisual
import com.creativegrpcx.cutetownlife.core.designsystem.Look
import com.creativegrpcx.cutetownlife.core.designsystem.PanelStyle
import com.creativegrpcx.cutetownlife.core.designsystem.PesoGlyph
import com.creativegrpcx.cutetownlife.core.designsystem.PixelButton
import com.creativegrpcx.cutetownlife.core.designsystem.PixelPanel
import com.creativegrpcx.cutetownlife.core.designsystem.PixelProgressBar
import com.creativegrpcx.cutetownlife.core.designsystem.PixelScale
import com.creativegrpcx.cutetownlife.core.designsystem.PixelTabs
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.PixelToast
import com.creativegrpcx.cutetownlife.core.designsystem.PriceChipVisual
import com.creativegrpcx.cutetownlife.core.designsystem.PriceTier
import com.creativegrpcx.cutetownlife.core.designsystem.PriceTierChips
import com.creativegrpcx.cutetownlife.core.designsystem.Primitives
import com.creativegrpcx.cutetownlife.core.designsystem.QualityStar
import com.creativegrpcx.cutetownlife.core.designsystem.QualityTier
import com.creativegrpcx.cutetownlife.core.designsystem.QuantityStepper
import com.creativegrpcx.cutetownlife.core.designsystem.SegmentedChoice
import com.creativegrpcx.cutetownlife.core.designsystem.SheetLayout
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing
import com.creativegrpcx.cutetownlife.core.designsystem.TabVisual
import com.creativegrpcx.cutetownlife.core.designsystem.ThemeMode
import com.creativegrpcx.cutetownlife.core.designsystem.ToastMessage
import com.creativegrpcx.cutetownlife.core.designsystem.ToastType

/** The states the catalog shows for buttons, tabs and chips (D-102's variants). */
private val ButtonStates = listOf(
    ControlState.Default,
    ControlState.Pressed,
    ControlState.Disabled,
    ControlState.Hover,
    ControlState.Focused,
)

/**
 * The design-system catalog: every component in every state, in one mode, for review against the Figma frames
 * (D-102 Review). The top row is live (try the stepper, the chips and the tabs); the rows below are fixed states.
 */
@Composable
fun Catalog(mode: ThemeMode, scale: PixelScale, modifier: Modifier = Modifier) {
    CuteTownTheme(mode = mode, scale = scale) {
        val background = if (mode == ThemeMode.Light) Primitives.Leaf500 else Primitives.Water900
        Box(modifier.background(background).padding(scale.dp(Spacing.Space2))) {
            PixelPanel(padding = Spacing.Space2) {
                Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space3))) {
                    PixelText("Cute Town Life · ${mode.name}", style = CuteTown.type.display)
                    Live()
                    States()
                }
            }
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(CuteTown.scale.dp(Spacing.Space1))) {
        PixelText(title, style = CuteTown.type.title)
        content()
    }
}

@Composable
private fun Live() {
    val scale = CuteTown.scale
    Section("Live") {
        var amount by remember { mutableIntStateOf(3) }
        var tier by remember { mutableStateOf(PriceTier.Fair) }
        var tab by remember { mutableIntStateOf(0) }
        Row(
            horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PixelButton("Plant", onClick = {})
            QuantityStepper(amount, { amount = it }, min = 0, max = 5, label = "Amount")
            PriceTierChips(tier, { tier = it })
        }
        PixelTabs(listOf("Bag", "Market", "Board"), tab, { tab = it }, disabled = setOf(2))
        var choice by remember { mutableStateOf("Off") }
        SegmentedChoice(listOf("Off", "On"), choice, { choice = it }, { it }, Modifier.width(scale.dp(96)))
        SegmentedChoice(listOf("Off", "On"), "On", {}, { it }, Modifier.width(scale.dp(96)), enabled = false)
    }
}

@Composable
private fun States() {
    val scale = CuteTown.scale
    val gap = Arrangement.spacedBy(scale.dp(Spacing.Space2))
    Section("Panel") {
        Row(horizontalArrangement = gap) {
            PixelPanel(Modifier.size(scale.dp(64), scale.dp(32))) { PixelText("Panel") }
            PixelPanel(Modifier.size(scale.dp(64), scale.dp(32)), style = PanelStyle.Inset) { PixelText("Inset") }
        }
    }
    Section("Button") {
        Row(horizontalArrangement = gap) {
            ButtonStates.forEach { ButtonVisual(it.name, Look(it)) }
        }
    }
    Section("Progress bar") {
        Row(horizontalArrangement = gap, verticalAlignment = Alignment.CenterVertically) {
            listOf(
                0.9f to GaugeLevel.High,
                0.5f to GaugeLevel.Mid,
                0.25f to GaugeLevel.Low,
                0.1f to GaugeLevel.Critical,
            )
                .forEach { (fraction, level) -> PixelProgressBar(fraction, level.name, level = level) }
        }
    }
    Section("Quality star and peso") {
        Row(horizontalArrangement = gap, verticalAlignment = Alignment.CenterVertically) {
            QualityStar(QualityTier.Silver)
            QualityStar(QualityTier.Gold)
            PesoGlyph()
            PixelText("2,500")
        }
    }
    Section("Item slot") {
        Row(horizontalArrangement = gap) {
            ItemSlotVisual(Look(ControlState.Default), null, null, QualityTier.Normal)
            ItemSlotVisual(Look(ControlState.Default), { TomatoIcon() }, 12, QualityTier.Normal)
            ItemSlotVisual(Look(ControlState.Selected), { TomatoIcon() }, 5, QualityTier.Silver)
            ItemSlotVisual(Look(ControlState.Disabled), { TomatoIcon() }, 1, QualityTier.Normal)
            ItemSlotVisual(Look(ControlState.Hover), { TomatoIcon() }, 3, QualityTier.Gold)
            ItemSlotVisual(Look(ControlState.Focused), { TomatoIcon() }, 8, QualityTier.Normal)
        }
    }
    Section("Quantity stepper: default, at min, at max") {
        Row(horizontalArrangement = gap) {
            QuantityStepper(2, {}, min = 0, max = 5, label = "Default")
            QuantityStepper(0, {}, min = 0, max = 5, label = "At min")
            QuantityStepper(5, {}, min = 0, max = 5, label = "At max")
        }
    }
    Section("Price chip") {
        (ButtonStates + ControlState.Selected).forEach { state ->
            Row(horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
                PriceTier.entries.forEach { PriceChipVisual(it, Look(state)) }
                PixelText(state.name, color = CuteTown.colors.textSecondary)
            }
        }
    }
    Section("Tab") {
        Row(horizontalArrangement = Arrangement.spacedBy(scale.dp(1))) {
            (ButtonStates + ControlState.Selected).forEach { TabVisual(it.name, Look(it)) }
        }
    }
    Section("Toast") {
        Row(horizontalArrangement = gap) {
            PixelToast(ToastMessage("Saved. See you tomorrow!", ToastType.Info))
            PixelToast(ToastMessage("Sold 12 kg of tomato", ToastType.Positive))
        }
        Row(horizontalArrangement = gap) {
            PixelToast(ToastMessage("Stamina low: rest soon", ToastType.Warning))
            PixelToast(ToastMessage("Not enough money. Tap to close", ToastType.Danger))
        }
    }
    Section("Sheet: bottom (portrait) and side panel (landscape)") {
        Row(horizontalArrangement = gap) {
            SheetFrame(180, 220, SheetLayout.Bottom)
            SheetFrame(320, 180, SheetLayout.Side)
        }
    }
}

/** A small phone-shaped frame with a sheet open in it. */
@Composable
private fun SheetFrame(widthArtPx: Int, heightArtPx: Int, layout: SheetLayout) {
    val scale = CuteTown.scale
    Box(
        Modifier
            .size(scale.dp(widthArtPx), scale.dp(heightArtPx))
            .background(Primitives.Leaf300)
            .clearAndSetSemantics { },
    ) {
        AdaptiveSheet(title = "Plot 3 · Empty", onDismiss = {}, layout = layout, tabs = {
            PixelTabs(listOf("Seeds", "Info"), 0, {})
        }) {
            PixelText("Choose a seed")
            PixelProgressBar(0.6f, "Growth", Modifier.width(scale.dp(80)))
            PixelButton("Plant", onClick = {})
        }
    }
}

/** A stand-in for the pack's 16 x 16 tomato icon (the catalog draws no pack art). */
@Composable
private fun TomatoIcon() {
    val scale = CuteTown.scale
    Canvas(Modifier.fillMaxSize().clearAndSetSemantics { }) {
        val unit = scale.px(this)
        drawCircle(Primitives.Berry600, radius = 6 * unit, center = Offset(8 * unit, 9 * unit))
        drawRect(Primitives.Leaf600, Offset(6 * unit, 2 * unit), Size(4 * unit, 2 * unit))
        drawRect(Color.White.copy(alpha = 0.5f), Offset(5 * unit, 6 * unit), Size(unit, unit))
    }
}
