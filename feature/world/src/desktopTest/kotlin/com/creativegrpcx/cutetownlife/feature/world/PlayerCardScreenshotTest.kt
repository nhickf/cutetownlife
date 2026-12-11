package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.creativegrpcx.cutetownlife.core.data.Connection
import com.creativegrpcx.cutetownlife.core.data.PlayerAt
import com.creativegrpcx.cutetownlife.core.data.PlayerToday
import com.creativegrpcx.cutetownlife.core.data.RunningGame
import com.creativegrpcx.cutetownlife.core.data.ServerInfo
import com.creativegrpcx.cutetownlife.core.data.ServerPlayer
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import com.creativegrpcx.cutetownlife.core.designsystem.LocalDesktopSheets
import com.creativegrpcx.cutetownlife.core.designsystem.ThemeMode
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.AwaySince
import com.creativegrpcx.cutetownlife.core.sim.Bedtime
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Helpers
import com.creativegrpcx.cutetownlife.core.sim.OrderSide
import com.creativegrpcx.cutetownlife.core.sim.Plaque
import com.creativegrpcx.cutetownlife.core.sim.PlayerAction
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import com.creativegrpcx.cutetownlife.core.sim.reduce
import com.creativegrpcx.cutetownlife.core.sim.wholesaleMidPrice
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat

/**
 * Renders a player's card (guest and host view) and Players in the pause menu (CTL-992, D-1004) to
 * docs/screenshots/CTL-992, Light, portrait (412 x 915) and landscape (915 x 412). The card and the list are built by
 * the screen's own functions from a solo world with three more humans.
 */
class PlayerCardScreenshotTest {
    private val out = File(designRepoRoot(), "docs/screenshots/CTL-992").apply { mkdirs() }

    private val map: TiledMap =
        TiledMap.parse("village-v1", File(designRepoRoot(), "docs/design/maps/village-v1.tmj").readText())
            .withFestival(null)

    private val world: GameState = run {
        val solo = GameState.newSolo(seed = 1, role = Role.FARMER)
        val me = solo.players.first { it.human }
        val mara = me.copy(
            id = "p9",
            name = "Mara",
            role = Role.VENDOR,
            deviceId = "d-p9",
            joinedDay = 2,
            plaques = mapOf(Plaque.GOLD_CROPS to 9, Plaque.FRIEND_OF_ALL to 12),
            inventory = me.inventory.add(ItemIds.TOMATO, 20, solo.date).add(ItemIds.CABBAGE, 12, solo.date),
        )
        val jun = me.copy(id = "p10", name = "Jun", role = Role.FISHER, deviceId = "d-p10", plaques = emptyMap())
        val ana = me.copy(
            id = "p11",
            name = "Ana",
            role = Role.BUTCHER,
            deviceId = "d-p11",
            plaques = emptyMap(),
            away = AwaySince(3),
            helpers = Helpers(animalKeeper = true),
        )
        val lea = me.copy(
            id = "p12",
            name = "Lea",
            role = Role.WORKER,
            deviceId = "d-p12",
            plaques = emptyMap(),
            bedtime = Bedtime(Clock.at(21, 10), passedOut = false),
        )
        var s = solo.copy(date = GameDate(14), players = solo.players + listOf(mara, jun, ana, lea))
        for ((item, qty) in listOf(ItemIds.TOMATO to 20L, ItemIds.CABBAGE to 12L)) {
            val price = s.wholesaleMidPrice("p9", item)
            s = reduce(s, PlayerAction("p9", Action.PostOrder(item, qty, price, 3, OrderSide.SELL))).state
        }
        s
    }
    private val me = world.players.first { it.human }

    private fun running(host: Boolean) = RunningGame(
        slot = 1,
        state = world,
        playerId = me.id,
        villageName = "Sampaguita",
        server = ServerInfo(
            worldId = "w1",
            worldName = "Sampaguita",
            hostName = if (host) me.name else "Nhick",
            youAreHost = host,
            players = emptyList<ServerPlayer>(),
            dayWaitsFor = emptyList(),
            timerEndsAt = null,
            connection = Connection.Connected,
            spots = mapOf("p9" to PlayerAt("market", 2, 2), "p10" to PlayerAt("village-v1", 50, 40)),
        ),
    )

    private fun base(): WorldUiState {
        val start = map.spawns.getValue("player-start")
        return WorldUiState(
            loading = false,
            hud = HudUi(
                time = "17:20",
                afterMidnight = false,
                date = "Dry 14 · Sun",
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

    @Test
    fun aPlayersCardAsAGuest() {
        val card = playerCard(running(host = false), PlayerCardView("p9"), emptySet(), canHost = false)!!
        render("card-guest", base().copy(playerCard = card))
    }

    @Test
    fun aPlayersCardAsTheHost() {
        val card = playerCard(running(host = true), PlayerCardView("p9"), setOf("p9"), canHost = true)!!
        render("card-host", base().copy(playerCard = card))
    }

    @Test
    fun theHostAsksBeforeABan() {
        val card = playerCard(
            running(host = true),
            PlayerCardView("p9", confirm = HostMove.BAN),
            emptySet(),
            canHost = true,
        )!!
        render("card-host-ban", base().copy(playerCard = card))
    }

    @Test
    fun playersInThePauseMenu() {
        val village = map
        val players = playersUi(running(host = true), "village-v1", Tile(4, 20), village, emptyList(), setOf("p10"))
        render(
            "pause-players",
            base().copy(pause = PauseMenu(saved = null, playersButton = true, players = players)),
        )
    }

    @Test
    fun thePauseMenuWithPlayers() =
        render("pause-menu", base().copy(pause = PauseMenu(saved = null, leaveGame = true, playersButton = true)))
}
