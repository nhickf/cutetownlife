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
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat

/** Renders the quarry's chips and sheets (D-1102) to PNGs in docs/screenshots/CTL-804, placeholder art only. */
class QuarryScreenshotTest {
    private val out = File(System.getProperty("screenshotsOut") ?: "build/screenshots", "CTL-804").apply { mkdirs() }

    private fun shot(name: String, content: @Composable () -> Unit) {
        val png = ImageComposeScene(width = 960, height = 540, density = Density(1f)) {
            CuteTownTheme { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopStart) { content() } }
        }.use { it.render().encodeToData(EncodedImageFormat.PNG)!!.bytes }
        val file = File(out, "$name.png")
        file.writeBytes(png)
        assertTrue(file.length() > 0)
    }

    @Test
    fun rendersTheQuarryChips() = shot("quarry-chips") {
        QuarryChipsView(QuarryChips(rocks = "Rocks left 7", carry = "Carry 12 / 20 kg"))
    }

    @Test
    fun rendersTheTravelSheet() = shot("travel-sheet") {
        TravelSheetView(
            TravelSheet(
                leaving = false,
                jeep = "Jeep or tricycle · ₱25 · 40 min",
                walk = "Walk · free · 60 min",
                canJeep = true,
            ),
        ) {}
    }

    @Test
    fun rendersThePassSheet() = shot("pass-sheet") {
        PassSheetView(
            PassSheet(
                price = "₱1,000",
                note = "Mining is a side income: it fits a Worker or a Farmer.",
                status = null,
                canBuy = true,
            ),
        ) {}
    }

    @Test
    fun rendersTheCartSheet() = shot("cart-sheet") {
        CartSheetView(
            CartSheet(
                holds = listOf("Stone · 30 kg", "Gravel · 12 kg"),
                carry = "Carry 8 / 20 kg",
                canTake = true,
                deliver = "Deliver · ₱20",
                canDeliver = true,
            ),
        ) {}
    }
}
