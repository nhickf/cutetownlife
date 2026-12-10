package com.creativegrpcx.cutetownlife.feature.play

import androidx.compose.runtime.Composable
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.creativegrpcx.cutetownlife.core.data.HostEvent
import com.creativegrpcx.cutetownlife.core.data.HostLogLine
import com.creativegrpcx.cutetownlife.core.data.HostReach
import com.creativegrpcx.cutetownlife.core.data.HostTimer
import com.creativegrpcx.cutetownlife.core.data.HostedGame
import com.creativegrpcx.cutetownlife.core.data.HostedNeighbour
import com.creativegrpcx.cutetownlife.core.data.HostedPlayer
import com.creativegrpcx.cutetownlife.core.data.PlayerToday
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.Helpers
import com.creativegrpcx.cutetownlife.core.sim.Role
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat

/**
 * Renders the hosting screen to docs/screenshots/CTL-987: phone portrait and landscape, a player's menu, the ban and
 * stop questions, and the desktop's wide layout with the log and a banned player. No atlas: initials stand in.
 */
class PlayCtl987ScreenshotTest {
    private val out = File(System.getProperty("screenshotsOut") ?: "build/screenshots", "CTL-987").apply { mkdirs() }

    private fun shoot(name: String, width: Int, height: Int, content: @Composable () -> Unit) {
        val png = ImageComposeScene(width = width, height = height, density = Density(1f)) {
            CuteTownTheme { content() }
        }.use { it.render(0L).encodeToData(EncodedImageFormat.PNG)!!.bytes }
        val file = File(out, "$name.png")
        file.writeBytes(png)
        assertTrue(file.length() > 0)
    }

    private val juan = HostedPlayer(
        "d-juan",
        "p1",
        "Juan",
        Role.FARMER,
        true,
        true,
        0,
        PlayerToday.Up(Clock(13 * 60 + 40)),
    )
    private val mara = HostedPlayer(
        "d-mara",
        "p2",
        "Mara",
        Role.VENDOR,
        false,
        true,
        45,
        PlayerToday.Asleep,
    )
    private val ben = HostedPlayer(
        "d-ben",
        "p3",
        "Ben",
        Role.FISHER,
        false,
        true,
        160,
        PlayerToday.Away(Helpers(farmhand = true)),
    )
    private val zed = HostedPlayer(
        "d-zed",
        "p4",
        "Zed",
        Role.WORKER,
        false,
        false,
        null,
        PlayerToday.Away(null),
    )

    private fun game(banned: List<String> = emptyList(), log: List<HostLogLine> = emptyList()) = HostedGame(
        worldId = "w1",
        worldName = "Bagong Nayon",
        joinLink = "ctl://join?h=192.168.1.20&p=4040&w=w1&v=0.1.0",
        port = 4040,
        who = HostReach.WIFI,
        password = "mango",
        timer = HostTimer.TEN,
        maxPlayers = 4,
        players = listOf(juan, mara, ben) + if (banned.isEmpty()) emptyList() else listOf(zed),
        banned = banned,
        address = "192.168.1.20",
        neighbours = listOf(HostedNeighbour("n1", "Rosa", Role.BUTCHER)),
        log = log,
    )

    private val state = HostingUiState(slot = 1, hosted = game())

    @Test
    fun hostingPhone() {
        shoot("hosting-phone-portrait", 412, 1300) { HostingScreen(state, {}) }
        shoot("hosting-phone-landscape", 915, 700) { HostingScreen(state, {}) }
        shoot("hosting-player-menu", 412, 1300) { HostingScreen(state.copy(menuFor = "d-mara"), {}) }
        shoot("hosting-ban-confirm", 412, 1300) {
            HostingScreen(state.copy(confirm = HostingConfirm.Ban("d-mara", "Mara")), {})
        }
        shoot("hosting-stop-confirm", 412, 1300) { HostingScreen(state.copy(confirm = HostingConfirm.Stop), {}) }
    }

    @Test
    fun hostingDesktop() {
        fun at(day: Int, event: HostEvent) = HostLogLine(0, GameDate(day), event)
        val log = listOf(
            at(13, HostEvent.Started),
            at(13, HostEvent.Joined("Mara")),
            at(13, HostEvent.Joined("Ben")),
            at(13, HostEvent.Slept("Mara")),
            at(13, HostEvent.TimerStarted(10)),
            at(13, HostEvent.Saved(GameDate(14))),
            at(14, HostEvent.Banned("Zed")),
            at(14, HostEvent.WentAway("Ben")),
        )
        val wide = HostingUiState(slot = 1, hosted = game(banned = listOf("d-zed"), log = log))
        shoot("hosting-desktop-wide", 1280, 720) { HostingScreen(wide, {}) }
        // The same window scrolled: taller, so the whole log shows.
        shoot("hosting-desktop-full", 1280, 1000) { HostingScreen(wide, {}) }
    }
}
