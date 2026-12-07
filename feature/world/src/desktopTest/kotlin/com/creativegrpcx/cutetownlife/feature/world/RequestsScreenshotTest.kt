package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import com.creativegrpcx.cutetownlife.core.designsystem.Primitives
import com.creativegrpcx.cutetownlife.core.designsystem.SheetLayout
import com.creativegrpcx.cutetownlife.core.designsystem.ThemeMode
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.render.PixelPoint
import com.creativegrpcx.cutetownlife.core.render.Sprite
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Request
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image

/**
 * Renders requests on screen (CTL-866, D-903) to docs/screenshots/CTL-866, from the engine's real state: the jobs
 * board's Requests and Mine tabs, Grandma Pilar's talk box with Give (and after it, with the love bubble and the mark
 * gone), the request mark over a villager, and the phone's Market board Requests tab; each in Light and Dusk, phone
 * portrait and landscape. No pack art: portraits and people are placeholders; the mark and the bubble are our art.
 */
class RequestsScreenshotTest {
    private val out = File(System.getProperty("screenshotsOut") ?: "build/screenshots", "CTL-866").apply { mkdirs() }
    private val docs = File(System.getProperty("screenshotsOut") ?: "../../docs/screenshots").parentFile

    private val atlas: Atlas by lazy {
        val dir = File(docs, "design/atlas")
        val image = Image.makeFromEncoded(File(dir, "our-art-v22.png").readBytes()).toComposeImageBitmap()
        val sprites = Atlas.parse(File(dir, "our-art-v22.json").readText())
            .filterKeys { it.startsWith("Emote/") || it.startsWith("Mark/") || it == "Icon/Heart" }
        Atlas(image = image, sprites = sprites)
    }

    /** A farmer at 09:00 with four requests on the board, two of them taken, and 6 kg tomato in the bag. */
    private val world: Pair<GameState, Player> = run {
        val start = GameState.newSolo(seed = 1, role = Role.FARMER)
        val me = start.players.first { it.human }
        val day = start.date.day
        fun request(id: Int, who: String, item: String, count: Long, pay: Long, due: Int, taken: Boolean = false) =
            Request(
                id,
                requester = who,
                itemId = item,
                count = count,
                pay = pay,
                postedOn = day,
                dueDay = day + due,
                takenBy = me.id.takeIf { taken },
            )
        val requests = listOf(
            request(1, "pilar", ItemIds.TOMATO, 5, 300, due = 1, taken = true),
            request(2, "ramon", "egg", 6, 70, due = 0, taken = true),
            request(3, "mel", "cabbage", 8, 410, due = 2),
            request(4, "joel", "tilapia", 3, 390, due = 4),
        )
        val human = me.copy(clock = Clock.at(9, 0), inventory = me.inventory.add(ItemIds.TOMATO, 6, start.date))
        val state = start.copy(
            players = start.players.map { if (it.id == human.id) human else it },
            requests = requests,
            nextRequestId = 5,
        )
        state to human
    }

    private fun shot(name: String, mode: ThemeMode, portrait: Boolean, content: @Composable (Boolean) -> Unit) {
        val (width, height) = if (portrait) 412 to 915 else 915 to 412
        val size = if (portrait) "portrait" else "landscape"
        val png = ImageComposeScene(width = width, height = height, density = Density(1f)) {
            CuteTownTheme(mode = mode) { content(portrait) }
        }.use { it.render(0L).encodeToData(EncodedImageFormat.PNG)!!.bytes }
        val file = File(out, "$name-${if (mode == ThemeMode.Light) "light" else "dusk"}-$size.png")
        file.writeBytes(png)
        assertTrue(file.length() > 0)
    }

    private fun eachMode(name: String, content: @Composable (Boolean) -> Unit) {
        for (mode in listOf(ThemeMode.Light, ThemeMode.Dusk)) {
            for (portrait in listOf(true, false)) shot(name, mode, portrait, content)
        }
    }

    @Composable
    private fun Backdrop(content: @Composable BoxScope.() -> Unit) {
        Box(Modifier.fillMaxSize().background(Primitives.Leaf500), contentAlignment = Alignment.BottomCenter) {
            content()
        }
    }

    private fun layoutOf(portrait: Boolean) = if (portrait) SheetLayout.Bottom else SheetLayout.Side

    private fun board(tab: JobsTab): JobsBoard {
        val (state, player) = world
        return state.jobsBoard(player).copy(tab = tab, requests = state.requestsView(player))
    }

    @Test
    fun theRequestsTab() {
        assertEquals(2, board(JobsTab.Requests).requests?.open?.size)
        eachMode("board-requests") { portrait ->
            Backdrop { JobsSheet(board(JobsTab.Requests), atlas, layoutOf(portrait)) {} }
        }
    }

    @Test
    fun theMineTab() {
        assertEquals("Mine (2)", board(JobsTab.Mine).requests?.mineLabel)
        eachMode("board-mine") { portrait ->
            Backdrop { JobsSheet(board(JobsTab.Mine), atlas, layoutOf(portrait)) {} }
        }
    }

    @Test
    fun theTalkBoxWithGive() {
        val (state, player) = world
        val talk = checkNotNull(state.talkUi(player, "pilar", null, null))
        assertEquals("Give 5 kg tomato", talk.give)
        eachMode("talk-give") { Backdrop { TalkBox(talk, atlas, {}, Modifier.padding(8.dp)) } }
    }

    @Test
    fun theTalkBoxAfterGiving() {
        val (state, player) = world
        val done = RequestDoneUi(1, "₱300", "+1 heart")
        val talk = checkNotNull(state.talkUi(player, "pilar", null, null, done)).copy(give = null, giveRequest = null)
        eachMode("talk-request-done") { portrait ->
            val unit = 2
            val feet = if (portrait) PixelPoint(103, 250) else PixelPoint(228, 80)
            Backdrop {
                Person(feet, unit)
                Box(Modifier.fillMaxSize()) {
                    EmoteBubble(EmotePop(REQUEST_DONE_EMOTE, 1, feet), atlas, PixelPoint(0, 0), unit)
                }
                TalkBox(talk, atlas, {}, Modifier.padding(8.dp))
            }
        }
    }

    @Test
    fun theMarkOverARequester() {
        val (state, player) = world
        assertTrue("mel" in state.requestMarks(player))
        eachMode("mark-over-mel") { portrait ->
            val unit = 3
            val feet = if (portrait) PixelPoint(68, 150) else PixelPoint(152, 90)
            val mark = checkNotNull(requestMarkSprite(true, feet, REQUEST_MARK_ID_BASE))
            Backdrop {
                Person(feet, unit)
                Sprite(
                    atlas,
                    mark.sprite,
                    Modifier
                        .align(Alignment.TopStart)
                        .offset((mark.rect.x * unit).dp, (mark.rect.y * unit).dp)
                        .size((mark.rect.w * unit).dp),
                )
            }
        }
    }

    @Test
    fun thePhoneTab() {
        val (state, player) = world
        val market = state.phoneMarket(player, PhoneMarketTab.Requests, null)
        assertEquals(2, market.requests?.open?.size)
        eachMode("phone-requests") { portrait ->
            Backdrop { PhoneMarketSheetView(market, layoutOf(portrait), atlas) {} }
        }
    }

    /** A placeholder person (no pack art here): a 32 x 32 art-px box standing at [feet]. */
    @Composable
    private fun BoxScope.Person(feet: PixelPoint, unit: Int) {
        Box(
            Modifier
                .align(Alignment.TopStart)
                .offset(((feet.x - 16) * unit).dp, ((feet.y - 32) * unit).dp)
                .size((32 * unit).dp)
                .background(Color(0xFFB07A9A)),
        )
    }
}
