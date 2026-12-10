package com.creativegrpcx.cutetownlife.feature.play

import androidx.compose.runtime.Composable
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.creativegrpcx.cutetownlife.core.data.HostReach
import com.creativegrpcx.cutetownlife.core.data.HostTimer
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat

/**
 * Renders Play together (Android and iOS) and the host setup (phone and PC) to docs/screenshots/CTL-986, portrait
 * (412 wide) and landscape (915 wide). The host setup is taller than a phone so the whole form shows without scrolling.
 */
class PlayCtl986ScreenshotTest {
    private val out = File(System.getProperty("screenshotsOut") ?: "build/screenshots", "CTL-986").apply { mkdirs() }

    private fun shoot(name: String, width: Int, height: Int, content: @Composable () -> Unit) {
        val png = ImageComposeScene(width = width, height = height, density = Density(1f)) {
            CuteTownTheme { content() }
        }.use { it.render(0L).encodeToData(EncodedImageFormat.PNG)!!.bytes }
        val file = File(out, "$name.png")
        file.writeBytes(png)
        assertTrue(file.length() > 0)
    }

    @Test
    fun playTogether() {
        for ((platform, label) in listOf(HostPlatform.Android to "android", HostPlatform.Ios to "ios")) {
            val state = PlayTogetherUiState(platform.canHost, platform.maxPlayers)
            shoot("play-together-$label-portrait", 412, 915) { PlayTogetherScreen(state, "0.1.0", {}, {}) }
            shoot("play-together-$label-landscape", 915, 412) { PlayTogetherScreen(state, "0.1.0", {}, {}) }
        }
    }

    @Test
    fun hostSetup() {
        val worlds = listOf(
            WorldChoice(1, "Bagong Nayon", "Juan · Farmer · Year 1 · Dry 14"),
            WorldChoice(2, "Sampaguita", "Mara · Vendor · Year 2 · Rainy 3"),
        )
        val phone = HostSetupUiState(worlds = worlds, selected = 2, password = "mango")
        shoot("host-setup-phone-portrait", 412, 1500) { HostSetupScreen(phone) {} }
        shoot("host-setup-phone-landscape", 915, 700) { HostSetupScreen(phone) {} }
        val pc = phone.copy(
            playerChoices = (2..8).toList(),
            maxPlayers = 6,
            timer = HostTimer.TWENTY,
            who = HostReach.ADDRESS,
            password = "",
        )
        shoot("host-setup-pc-landscape", 915, 700) { HostSetupScreen(pc) {} }
        val empty = HostSetupUiState()
        shoot("host-setup-no-saves-portrait", 412, 1400) { HostSetupScreen(empty) {} }
    }
}
