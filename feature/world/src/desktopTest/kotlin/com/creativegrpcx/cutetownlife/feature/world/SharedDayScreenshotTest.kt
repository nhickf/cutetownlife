package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import com.creativegrpcx.cutetownlife.core.designsystem.LocalDesktopSheets
import com.creativegrpcx.cutetownlife.core.designsystem.ThemeMode
import com.creativegrpcx.cutetownlife.core.render.PixelPoint
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import com.creativegrpcx.cutetownlife.core.sim.Role
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.time.TimeSource
import org.jetbrains.skia.EncodedImageFormat

/**
 * Renders the shared day (CTL-989, D-1003) to docs/screenshots/CTL-989, Light, portrait (412 x 915) and landscape
 * (915 x 412): the plaza with two other players and their name tags, Sleeping…, the timer chip, the connection-lost
 * banner and the can't-reach sheet, and the night summary with "Everyone slept." and Between players. Placeholder art
 * only (no atlas), the real village map.
 */
class SharedDayScreenshotTest {
    private val out = File(designRepoRoot(), "docs/screenshots/CTL-989").apply { mkdirs() }

    private val map: TiledMap =
        TiledMap.parse("village-v1", File(designRepoRoot(), "docs/design/maps/village-v1.tmj").readText())
            .withFestival(null)

    private fun hud() = HudUi(
        time = "9:40",
        afterMidnight = false,
        date = "Dry 12 · Fri",
        weather = WeatherIcon.Clear,
        cash = "₱12,480",
        stamina = 80,
        maxStamina = 100,
    )

    private fun base(): WorldUiState {
        val start = map.spawns.getValue("player-start")
        return WorldUiState(
            loading = false,
            hud = hud(),
            map = map,
            arrival = Arrival(map.id, start, serial = 1),
            otherPlayers = listOf(
                OtherPlayerUi(
                    "p2",
                    "Mara",
                    Role.VENDOR,
                    playerTag("Mara", Role.VENDOR),
                    emptyList(),
                    start.shift(-14, -6),
                    0,
                ),
                OtherPlayerUi(
                    "p3",
                    "Jun",
                    Role.FISHER,
                    playerTag("Jun", Role.FISHER),
                    emptyList(),
                    start.shift(26, 44),
                    1,
                ),
            ),
        )
    }

    private fun PixelPoint.shift(dx: Int, dy: Int) = PixelPoint(x + dx, y + dy)

    private fun render(name: String, ui: WorldUiState) {
        for (portrait in listOf(true, false)) {
            val (w, h) = if (portrait) 412 to 915 else 915 to 412
            val png = ImageComposeScene(width = w, height = h, density = Density(1f)) {
                CompositionLocalProvider(LocalDesktopSheets provides false) {
                    CuteTownTheme(mode = ThemeMode.Light) { WorldScreen(ui, onAction = {}) }
                }
            }.use {
                it.render(0L)
                it.render(600_000_000L)
                it.render(1_200_000_000L).encodeToData(EncodedImageFormat.PNG)!!.bytes
            }
            val file = File(out, "$name-${if (portrait) "portrait" else "landscape"}.png")
            file.writeBytes(png)
            assertTrue(file.length() > 0)
        }
    }

    private fun timer(leftMillis: Long = 118_000L) =
        TimerUi(endsAt = leftMillis, leftMillis = leftMillis, seen = TimeSource.Monotonic.markNow())

    @Test
    fun thePlazaWithOtherPlayers() = render("plaza-players", base())

    @Test
    fun theTimerChip() = render("timer-chip", base().copy(timerChip = timer()))

    @Test
    fun sleeping() {
        val rows = listOf(
            SleepRowUi("Nhick", "Farmer", "Asleep", you = true),
            SleepRowUi("Jun", "Fisher", "Up · 21:10", you = false),
            SleepRowUi("Mara", "Vendor", "Asleep", you = false),
        )
        render("sleeping", base().copy(otherPlayers = emptyList(), sleeping = SleepingUi(rows, timer())))
    }

    @Test
    fun connectionLost() = render("connection-lost", base().copy(connectionLost = connectionLostLine(2)))

    @Test
    fun cantReach() = render("cant-reach", base().copy(cantReach = CantReachUi("Nhick")))

    @Test
    fun theNightSummary() {
        val sheet = NightSheet(
            title = "Dry 12 is done",
            stall = emptyList(),
            today = listOf(SummaryLine("Board sales", 360, LineKind.Income)),
            total = SummaryLine("Today", 360, LineKind.Total),
            goods = emptyList(),
            growth = emptyList(),
            storms = emptyList(),
            cashNow = SummaryLine("Cash now", 12_840, LineKind.Total),
            owed = null,
            tomorrow = "Dry 13 · Sat · Clear",
            wake = "Wake at 05:00 with full stamina",
            heading = EVERYONE_SLEPT,
            between = listOf(
                SummaryLine("Mara bought 20 kg tomato from your board order."),
                SummaryLine("You bought 12 kg tilapia from Jun's board order."),
            ),
        )
        render("night-summary", base().copy(otherPlayers = emptyList(), night = sheet))
    }
}
