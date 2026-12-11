package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import com.creativegrpcx.cutetownlife.core.designsystem.LocalDesktopSheets
import com.creativegrpcx.cutetownlife.core.designsystem.ThemeMode
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import com.creativegrpcx.cutetownlife.core.sim.BoardTrade
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.HelperNight
import com.creativegrpcx.cutetownlife.core.sim.HelpersStopped
import com.creativegrpcx.cutetownlife.core.sim.OrderSide
import com.creativegrpcx.cutetownlife.core.sim.PlayerNight
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat

/**
 * Renders leaving with helpers and while you were away (CTL-990, D-1003) to docs/screenshots/CTL-990, Light, portrait
 * (412 x 915) and landscape (915 x 412): the pause menu with Leave game, the leave sheet, and the away card after 3
 * nights and after 9 (on hold). The sheet and the cards are built by the screen's own functions from a solo world.
 */
class LeavingScreenshotTest {
    private val out = File(designRepoRoot(), "docs/screenshots/CTL-990").apply { mkdirs() }

    private val map: TiledMap =
        TiledMap.parse("village-v1", File(designRepoRoot(), "docs/design/maps/village-v1.tmj").readText())
            .withFestival(null)

    private val solo = GameState.newSolo(seed = 1, role = Role.FARMER)
    private val me = solo.players.first { it.human }

    private fun base(): WorldUiState {
        val start = map.spawns.getValue("player-start")
        return WorldUiState(
            loading = false,
            hud = HudUi(
                time = "17:20",
                afterMidnight = false,
                date = "Dry 12 · Fri",
                weather = WeatherIcon.Clear,
                cash = "₱12,480",
                stamina = 60,
                maxStamina = 100,
            ),
            map = map,
            arrival = Arrival(map.id, start, serial = 1),
        )
    }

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

    private fun night(helpers: HelperNight, trades: List<BoardTrade> = emptyList()) = PlayerNight(
        playerId = me.id,
        sales = emptyList(),
        rent = 0,
        spoiled = emptyMap(),
        helpers = helpers,
        boardTrades = trades,
    )

    @Test
    fun thePauseMenuWithLeaveGame() =
        render("pause-menu", base().copy(pause = PauseMenu(saved = null, leaveGame = true)))

    @Test
    fun theLeaveSheet() {
        val choice = LeaveChoice(farmhand = true, animalKeeper = false, stallKeeper = true)
        val sheet = solo.leaveSheet(me, "Sampaguita", choice)
        render("leave-sheet", base().copy(pause = PauseMenu(saved = null, leaveGame = true, leave = sheet)))
    }

    @Test
    fun whileYouWereAwayShort() {
        val mara = me.copy(id = "p9", name = "Mara", role = Role.VENDOR, deviceId = "d-p9")
        val world = solo.copy(date = GameDate(15), players = solo.players + mara)
        val nights = listOf(
            night(HelperNight(1, watered = 6, wages = 270, listed = mapOf(ItemIds.TOMATO to 20L))),
            night(
                HelperNight(2, watered = 6, harvested = mapOf(ItemIds.TOMATO to 12L), wages = 270),
                listOf(BoardTrade(1, OrderSide.SELL, ItemIds.TOMATO, 20, 900, "p9", posted = true)),
            ),
            night(HelperNight(3, watered = 6, wages = 270)),
        )
        render("away-short", base().copy(awayCard = awayCard(nights, world)))
    }

    @Test
    fun whileYouWereAwayOnHold() {
        val world = solo.copy(date = GameDate(20))
        val nights = (2..9).map { day ->
            if (day > 7) {
                night(HelperNight(day, onHold = true, stopped = HelpersStopped.AWAY_TOO_LONG.takeIf { day == 8 }))
            } else {
                night(HelperNight(day, watered = 4, wages = 120))
            }
        }
        render("away-on-hold", base().copy(awayCard = awayCard(nights, world)))
    }
}
