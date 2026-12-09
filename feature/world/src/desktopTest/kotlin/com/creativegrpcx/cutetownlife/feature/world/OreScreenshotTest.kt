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
import com.creativegrpcx.cutetownlife.core.sim.Balance
import com.creativegrpcx.cutetownlife.core.sim.shopPrice
import com.creativegrpcx.cutetownlife.core.ui.pesos
import java.io.File
import kotlin.math.floor
import kotlin.test.Test
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat

/**
 * Renders the using-ore sheets (D-1104) to docs/screenshots/CTL-806, no atlas: Ramon's Smelt tab (before and with
 * bars in the furnace), the junkshop, the Hardware Store's Sell tab and the Village Fund (a sale it can't pay, and
 * Donate). The numbers are the engine's at the default tunables on a quiet day.
 */
class OreScreenshotTest {
    private val out = File(System.getProperty("screenshotsOut") ?: "build/screenshots", "CTL-806").apply { mkdirs() }

    private fun shot(name: String, content: @Composable () -> Unit) {
        val png = ImageComposeScene(width = 960, height = 540, density = Density(1f)) {
            CuteTownTheme { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { content() } }
        }.use { it.render().encodeToData(EncodedImageFormat.PNG)!!.bytes }
        val file = File(out, "$name.png")
        file.writeBytes(png)
        assertTrue(file.length() > 0)
    }

    private val smelt = SmeltSheet(
        hours = "Open 08:00–17:00. Leaving ore takes 10 min.",
        tone = Tone.Info,
        intro = "Ramon smelts overnight: 4 ore and 1 coal make a bar. ₱30 a bar.",
        coal = "Coal: 3 kg held · 1 kg a bar",
        rows = listOf(
            SmeltRow(ItemIdsForShots.COPPER, "Copper ore 9 → 2 bars", 2, "Smelt 2 · ₱60", enabled = true),
            SmeltRow(
                ItemIdsForShots.SILVER,
                "Silver ore 2 (need 4)",
                0,
                "Smelt",
                enabled = false,
                why = "Need 4 silver ore for a bar.",
            ),
        ),
        empty = "",
        furnace = null,
    )

    @Test
    fun rendersTheSmeltTab() = shot("smelt") { SmeltSheetView(smelt) {} }

    @Test
    fun rendersTheFurnaceTonight() = shot("smelt-furnace") {
        SmeltSheetView(
            smelt.copy(
                coal = "Coal: 1 kg held · 1 kg a bar",
                rows = listOf(
                    SmeltRow(
                        ItemIdsForShots.COPPER,
                        "Copper ore 1 (need 4)",
                        0,
                        "Smelt",
                        enabled = false,
                        why = "Need 4 copper ore for a bar.",
                    ),
                ),
                furnace = "In the furnace: 2 copper bars. Ready tomorrow from 06:00, in your bag.",
            ),
        ) {}
    }

    @Test
    fun rendersTheJunkshop() = shot("junkshop") {
        JunkshopSheetView(
            JunkshopSheet(
                hours = "Open 08:00–17:00. Selling takes 10 min.",
                tone = Tone.Info,
                rows = listOf(
                    row(ItemIdsForShots.COPPER, "Copper ore", 9, "pc"),
                    row(ItemIdsForShots.SILVER, "Silver ore", 2, "pc"),
                ),
                empty = "",
                note = "Joel pays 60% for silver ore, quartz, amethyst until the jeweler comes. " +
                    "Bars, stone and gravel sell at the Hardware Store.",
            ),
        ) {}
    }

    @Test
    fun rendersTheHardwareStoresSellTab() = shot("hardware-sell") {
        StoreSheetView(
            StoreSheet(
                tab = StoreTab.Sell,
                rows = emptyList(),
                hours = "Open 08:00–17:00. Selling takes 10 min.",
                tone = Tone.Info,
                sell = listOf(row("stone", "Stone", 40, "kg"), row("copper_bar", "Copper bar", 2, "pc")),
            ),
        ) {}
    }

    @Test
    fun rendersAFundThatCantPay() = shot("fund-cant-pay") {
        FundSheetView(
            FundSheet(
                tab = FundTab.Sell,
                inFund = "In the fund now ₱100",
                rates = "The fund buys stone ₱5/kg, gravel ₱4/kg for the village's projects, paid out of the fund.",
                rows = listOf(
                    SellRow(
                        "stone",
                        "Stone",
                        "Have 50 kg",
                        "₱5/kg",
                        "Sell all · ₱250",
                        enabled = false,
                        why = "The fund has ₱100: it can't pay ₱250 for it.",
                    ),
                ),
                empty = "",
                donate = noDonate,
            ),
        ) {}
    }

    @Test
    fun rendersTheDonateTab() = shot("fund-donate") {
        FundSheetView(
            FundSheet(
                tab = FundTab.Donate,
                inFund = "In the fund now ₱5,000",
                rates = "",
                rows = emptyList(),
                empty = "",
                donate = noDonate,
            ),
        ) {}
    }

    /** The Donate tab with no town project running (CTL-933 shows the others in TownProjectsScreenshotTest). */
    private val noDonate = DonateUi(
        card = null,
        empty = NO_PROJECT_LINE,
        amount = 0,
        max = 0,
        missing = 0,
        button = "Donate",
        enabled = false,
        why = "No project",
        goods = emptyList(),
        note = DONATE_NOTE,
    )

    /** A shop's row at the engine's default price (the wholesale formula at normal stock, the junkshop's 60%). */
    private fun row(itemId: String, name: String, held: Long, unit: String): SellRow {
        val price = Balance.DEFAULT.shopPrice(itemId)
        return SellRow(
            itemId = itemId,
            name = name,
            have = if (unit == "kg") "Have $held kg" else "Have $held",
            price = "${pesos(floor(price + 0.5).toLong())}/$unit",
            button = "Sell all · ${pesos(floor(price * held + 0.5).toLong())}",
            enabled = true,
        )
    }

    private object ItemIdsForShots {
        const val COPPER = "copper_ore"
        const val SILVER = "silver_ore"
    }
}
