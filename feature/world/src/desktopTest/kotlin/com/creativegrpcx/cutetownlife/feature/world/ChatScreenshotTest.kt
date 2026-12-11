package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.creativegrpcx.cutetownlife.core.data.ChatSaid
import com.creativegrpcx.cutetownlife.core.data.ChatSay
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import com.creativegrpcx.cutetownlife.core.designsystem.LocalDesktopSheets
import com.creativegrpcx.cutetownlife.core.designsystem.ThemeMode
import com.creativegrpcx.cutetownlife.core.render.PixelPoint
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import com.creativegrpcx.cutetownlife.core.sim.Quality
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat

/**
 * Renders chat (CTL-991, D-1004) to docs/screenshots/CTL-991, Light, portrait (412 x 915) and landscape (915 x 412):
 * the tray, the Selling… sheet, the bubbles with the small log, and the chat log. Placeholder art only (no atlas), the
 * real village map. The screen forgets lines that were there when chat first showed (ChatFade.seed), so each shot
 * composes once with no lines and then gets them, as a live game does.
 */
class ChatScreenshotTest {
    private val out = File(designRepoRoot(), "docs/screenshots/CTL-991").apply { mkdirs() }

    private val map: TiledMap =
        TiledMap.parse("village-v1", File(designRepoRoot(), "docs/design/maps/village-v1.tmj").readText())
            .withFestival(null)

    private fun base(): WorldUiState {
        val start = map.spawns.getValue("player-start")
        return WorldUiState(
            loading = false,
            hud = HudUi(
                time = "14:20",
                afterMidnight = false,
                date = "Dry 12 · Fri",
                weather = WeatherIcon.Clear,
                cash = "₱12,480",
                stamina = 80,
                maxStamina = 100,
            ),
            map = map,
            arrival = Arrival(map.id, start, serial = 1),
            otherPlayers = listOf(
                OtherPlayerUi(
                    "p2",
                    "Mara",
                    Role.VENDOR,
                    playerTag("Mara", Role.VENDOR),
                    emptyList(),
                    PixelPoint(start.x - 30, start.y - 20),
                    0,
                ),
                OtherPlayerUi(
                    "p3",
                    "Jun",
                    Role.FISHER,
                    playerTag("Jun", Role.FISHER),
                    emptyList(),
                    PixelPoint(start.x + 34, start.y + 40),
                    1,
                ),
            ),
            chat = ChatUi(active = true, button = true),
        )
    }

    private fun render(name: String, ui: WorldUiState) {
        for (portrait in listOf(true, false)) {
            val (w, h) = if (portrait) 412 to 915 else 915 to 412
            var shown by mutableStateOf(base())
            val png = ImageComposeScene(width = w, height = h, density = Density(1f)) {
                CompositionLocalProvider(LocalDesktopSheets provides false) {
                    CuteTownTheme(mode = ThemeMode.Light) { WorldScreen(shown, onAction = {}) }
                }
            }.use {
                it.render(0L)
                it.render(100_000_000L)
                shown = ui
                it.render(200_000_000L)
                it.render(700_000_000L)
                it.render(1_200_000_000L).encodeToData(EncodedImageFormat.PNG)!!.bytes
            }
            val file = File(out, "$name-${if (portrait) "portrait" else "landscape"}.png")
            file.writeBytes(png)
            assertTrue(file.length() > 0)
        }
    }

    private fun line(id: Long, who: String, name: String, say: ChatSaid, time: String = "14:18", you: Boolean = false) =
        ChatLineUi(
            id = id,
            playerId = who,
            name = name,
            you = you,
            text = "$name: ${say.ui().text}",
            grey = false,
            time = time,
            say = say.ui(),
            findable = say.say == ChatSay.SELLING && !you,
        )

    private fun grey(id: Long, who: String, text: String, time: String) =
        ChatLineUi(id, who, text.substringBefore(' '), false, text, grey = true, time = time)

    private val selling = ChatSaid(ChatSay.SELLING, ItemIds.TOMATO, Quality.SILVER, 45)

    @Test
    fun theTray() = render("tray", base().copy(chat = base().chat.copy(tray = ChatTrayUi.DEFAULT)))

    @Test
    fun theSellingSheet() {
        val goods = listOf(
            SellingGoodUi(ItemIds.TOMATO, Quality.NORMAL, "Tomato", 12, selected = false),
            SellingGoodUi(ItemIds.TOMATO, Quality.SILVER, "Tomato", 8, selected = true),
            SellingGoodUi(ItemIds.EGG, Quality.NORMAL, "Egg", 20, selected = false),
        )
        val sheet = SellingSheet(
            goods = goods,
            itemId = ItemIds.TOMATO,
            quality = Quality.SILVER,
            quantity = 8,
            maxQuantity = 8,
            unit = "kg",
            price = 45,
            minPrice = 22,
            maxPrice = 90,
            market = "Market ₱40–₱48",
            preview = selling.ui(),
            alsoPost = true,
            postLine = "Posts a 1-day sell order · fee ₱11",
            feePesos = 11,
            enabled = true,
        )
        render("selling", base().copy(chat = base().chat.copy(selling = sheet)))
    }

    @Test
    fun theBubblesAndSmallLog() {
        val mine = ChatSaid(ChatSay.THANKS)
        val wave = ChatSaid(ChatSay.WAVE)
        val lines = listOf(
            grey(1, "p3", "Jun joined the game.", "14:15"),
            line(2, "p2", "Mara", selling, "14:19"),
            line(3, "p3", "Jun", wave, "14:20"),
            line(4, "p1", "You", mine, "14:20", you = true),
        )
        val chat = base().chat.copy(
            bubbles = listOf(
                ChatBubbleUi(4, "p1", true, mine.ui()),
                ChatBubbleUi(2, "p2", false, selling.ui()),
                ChatBubbleUi(3, "p3", false, wave.ui()),
            ),
            recent = lines.takeLast(3),
        )
        render("bubbles", base().copy(chat = chat))
    }

    @Test
    fun theChatLog() {
        val lines = listOf(
            grey(1, "p2", "Mara joined the game.", "09:02"),
            grey(2, "p3", "Jun joined the game.", "09:40"),
            line(3, "p2", "Mara", ChatSaid(ChatSay.GOOD_MORNING), "09:41"),
            line(4, "p2", "Mara", selling, "10:05"),
            line(5, "p1", "You", ChatSaid(ChatSay.THANKS), "10:06", you = true),
            grey(6, "p3", "Jun left the game.", "11:30"),
        )
        render("chat-log", base().copy(chat = base().chat.copy(log = ChatLogUi(lines))))
    }
}
