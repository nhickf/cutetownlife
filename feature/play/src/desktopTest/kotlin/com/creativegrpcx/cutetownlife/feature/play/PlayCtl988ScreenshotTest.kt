package com.creativegrpcx.cutetownlife.feature.play

import androidx.compose.runtime.Composable
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.creativegrpcx.cutetownlife.core.data.JoinFailure
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat

/** Renders the Join screens to docs/screenshots/CTL-988 (phone portrait, one landscape). No atlas needed. */
class PlayCtl988ScreenshotTest {
    private val out = File(System.getProperty("screenshotsOut") ?: "build/screenshots", "CTL-988").apply { mkdirs() }

    private fun shoot(name: String, width: Int = 412, height: Int = 915, content: @Composable () -> Unit) {
        val png = ImageComposeScene(width = width, height = height, density = Density(1f)) {
            CuteTownTheme { content() }
        }.use { it.render(0L).encodeToData(EncodedImageFormat.PNG)!!.bytes }
        val file = File(out, "$name.png")
        file.writeBytes(png)
        assertTrue(file.length() > 0)
    }

    private val recent = listOf(RecentRowUi("w0", "Bagong Nayon", "Mara (Vendor) · Dry 14", "Yesterday"))

    private val nearby = listOf(
        NearbyRowUi(
            "w1",
            "Sampaguita",
            "Nhick's game",
            "2 of 4",
            "Password",
            true,
            null,
            true,
            needsPassword = true,
            hostName = "Nhick",
        ),
        NearbyRowUi("w2", "Mabuhay", "Ana's game", "4 of 4", "Full", false, "Full: 4 of 4 playing", false),
        NearbyRowUi(
            "w3",
            "Tala",
            "Leo's game",
            "1 of 8",
            "Needs v0.2.0",
            false,
            "Needs v0.2.0: update the game",
            false,
        ),
    )

    private val list =
        JoinUiState(recent = recent, nearby = nearby, versionLine = "Everyone needs the same game version (v0.1.0)")

    private fun err(why: JoinFailure, world: String? = "Sampaguita", host: String? = "Nhick") =
        list.copy(error = JoinUiState.errorFor(why, world, host))

    @Test
    fun lists() {
        shoot("join-list", 412, 1300) { JoinScreen(list, {}) }
        shoot("join-list-landscape", 915, 760) { JoinScreen(list, {}) }
        shoot("join-empty") { JoinScreen(JoinUiState(versionLine = list.versionLine), {}) }
    }

    @Test
    fun sheets() {
        shoot("address") { JoinScreen(list.copy(address = AddressUi("192.168.1.23", "4040")), {}) }
        shoot("password") {
            JoinScreen(list.copy(password = PasswordUi(JoinUiState.passwordTitle("Nhick"), "mango22", true)), {})
        }
        shoot("joining") { JoinScreen(list.copy(joining = JoiningUi(1)), {}) }
    }

    @Test
    fun errors() {
        shoot("error-cant-reach") { JoinScreen(err(JoinFailure.CantReach), {}) }
        shoot("error-full") { JoinScreen(err(JoinFailure.Full), {}) }
        shoot("error-other-version") { JoinScreen(err(JoinFailure.OtherVersion("0.2.0")), {}) }
        shoot("error-wrong-password") { JoinScreen(err(JoinFailure.WrongPassword), {}) }
        shoot("error-banned") { JoinScreen(err(JoinFailure.Banned), {}) }
    }

    @Test
    fun visitAndKit() {
        val visit = FirstVisitUi(
            "Welcome to Sampaguita",
            "Rainy 9 · Year 1",
            "12 residents · 2 of 4 players",
            listOf(
                PersonRowUi("Nhick", "Farmer", "Host"),
                PersonRowUi("Ben", "Fisher", null),
                PersonRowUi("Rosa", "Vendor", "AI neighbour"),
                PersonRowUi("Lito", "Butcher", "AI neighbour"),
                PersonRowUi("Maya", "Worker", "AI neighbour"),
            ),
        )
        shoot("first-visit") { JoinScreen(list.copy(firstVisit = visit), {}) }
        val kit = WelcomeKitUi(
            "Welcome to Sampaguita",
            listOf(
                KitLineUi("Role", "Fisher"),
                KitLineUi("Join grant", "₱4,250"),
                KitLineUi("Cash", "₱7,250"),
                KitLineUi("In your bag", "Bait × 10"),
                KitLineUi("Tools", "Rod"),
            ),
            JoinUiState.PILAR_LINE,
        )
        shoot("welcome-kit") { JoinScreen(list.copy(kit = kit), {}) }
    }
}
