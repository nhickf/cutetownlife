package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.creativegrpcx.cutetownlife.core.data.RunningGame
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import com.creativegrpcx.cutetownlife.core.designsystem.ThemeMode
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.PlayerAction
import com.creativegrpcx.cutetownlife.core.sim.Plot
import com.creativegrpcx.cutetownlife.core.sim.Storm
import com.creativegrpcx.cutetownlife.core.sim.StormStrength
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.reduce
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat

/**
 * Renders crop insurance on screen (CTL-847, D-205) to docs/screenshots/CTL-847 on the engine's real state, no atlas,
 * in Light and Dusk: a farmer with 4 plots on Rainy 1 at the bank window's Insure tab before and after buying, and the
 * landfall card of an insured field with tonight's payout.
 */
class InsuranceScreenshotTest {
    private val out = File(System.getProperty("screenshotsOut") ?: "build/screenshots", "CTL-847").apply { mkdirs() }

    private fun shot(name: String, content: @Composable () -> Unit) {
        listOf(ThemeMode.Light to "light", ThemeMode.Dusk to "dusk").forEach { (mode, suffix) ->
            val png = ImageComposeScene(width = 412, height = 915, density = Density(1f)) {
                CuteTownTheme(mode = mode) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) { content() }
                }
            }.use {
                // A second frame: the tab row scrolls to the Insure tab once it is laid out.
                it.render(0)
                it.render(FRAME_NS).encodeToData(EncodedImageFormat.PNG)!!.bytes
            }
            val file = File(out, "$name-$suffix.png")
            file.writeBytes(png)
            assertTrue(file.length() > 0)
        }
    }

    /** A farmer on Rainy 1 at 09:00 with ₱3,000 and [plots]; no storm is rolled. */
    private fun farmer(plots: List<Plot> = List(4) { Plot.Empty }): GameState {
        val state = GameState.newFarmer(seed = 1).let {
            it.copy(date = GameDate(RAINY_1), tunables = it.tunables.copy(stormTenthsPerSeason = emptyMap()))
        }
        val human = state.human.copy(clock = Clock.at(9, 0), cash = 3_000, plots = plots)
        return state.copy(players = state.players.map { if (it.id == human.id) human else it })
    }

    private val GameState.human: Player get() = players.first { it.human }

    private fun GameState.act(action: Action): GameState {
        val outcome = reduce(this, PlayerAction(human.id, action))
        assertNull(outcome.rejection)
        return outcome.state
    }

    @Test
    fun rendersTheInsureTabBeforeBuying() {
        val state = farmer()
        val sheet = state.bankSheet(state.human, BankTab.Insure, null)
        assertEquals("₱180 a plot · 4 plots · ₱720", sheet.insure?.price)
        shot("insure") { BankSheetView(sheet) {} }
    }

    @Test
    fun rendersTheInsureTabAfterBuying() {
        val state = farmer().act(Action.BuyCropInsurance)
        val sheet = state.bankSheet(state.human, BankTab.Insure, null)
        assertEquals("Insured for this season", sheet.insure?.status)
        shot("insure-bought") { BankSheetView(sheet) {} }
    }

    @Test
    fun rendersTheLandfallCardWithAPayout() {
        val growing = { crop: String -> Plot.Growing(crop, 6, false, 12, 24, 0) }
        val insured = farmer(
            listOf(growing(ItemIds.TOMATO), growing(ItemIds.TOMATO), growing(ItemIds.CORN), Plot.Empty),
        )
            .act(Action.BuyCropInsurance)
        val warned = insured.copy(storms = listOf(Storm(StormStrength.TYPHOON, insured.date.next(), insured.date, 40)))
        val morning = warned.act(Action.Sleep)
        val storm = assertNotNull(morning.lastNight?.landfall)
        val card = landfallCard(storm, RunningGame(1, morning, morning.human.id, "Bagong Nayon"))
        assertTrue(card.field.last().startsWith("Insurance pays "))
        shot("landfall-insured") {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { LandfallCardPanel(card, {}) }
        }
    }

    private companion object {
        const val RAINY_1 = 29
        const val FRAME_NS = 100_000_000L
    }
}
