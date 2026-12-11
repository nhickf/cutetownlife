package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import com.creativegrpcx.cutetownlife.core.data.ChatSaid
import com.creativegrpcx.cutetownlife.core.data.ChatSay
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.render.PixelPoint
import com.creativegrpcx.cutetownlife.core.sim.Quality
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * CTL-991: a speech bubble stays 4 seconds and a newer line of the same speaker replaces it; the small log's lines fade
 * 10 seconds after they came. Both run on the test's Compose clock (never the StateFlow).
 */
@OptIn(ExperimentalTestApi::class)
class ChatBubblesTest {
    private fun bubble(id: Long, who: String, say: ChatSay, you: Boolean = false) =
        ChatBubbleUi(id, who, you, ChatSaid(say).ui())

    private fun line(id: Long, text: String, grey: Boolean = false) =
        ChatLineUi(id, "p9", "Mara", you = false, text = text, grey = grey, time = "5:00")

    @Test
    fun aBubbleShowsForFourSecondsAndANewLineReplacesIt() = runComposeUiTest {
        mainClock.autoAdvance = false
        val fade = ChatFade()
        var bubbles by mutableStateOf(listOf(bubble(1, "p9", ChatSay.THANKS)))
        setContent {
            CuteTownTheme {
                Box(Modifier.fillMaxSize()) {
                    ChatBubbles(
                        bubbles,
                        you = PixelPoint(100, 100),
                        others = mapOf("p9" to PixelPoint(200, 100)),
                        atlas = Atlas.Placeholder,
                        camera = PixelPoint(0, 0),
                        unit = 2,
                        fade = fade,
                    )
                }
            }
        }
        mainClock.advanceTimeBy(100)
        onNodeWithTag("$CHAT_BUBBLE_TAG:p9").assertIsDisplayed()
        onNodeWithText("Thanks!").assertIsDisplayed()

        // 3 s on, a new line replaces the old one at once.
        mainClock.advanceTimeBy(3_000)
        onNodeWithText("Thanks!").assertIsDisplayed()
        bubbles = listOf(bubble(2, "p9", ChatSay.GOOD_NIGHT))
        mainClock.advanceTimeBy(100)
        onNodeWithText("Good night!").assertIsDisplayed()
        onNodeWithText("Thanks!").assertDoesNotExist()

        // The new one has its own 4 s: 6 s after the first line it is still there ...
        mainClock.advanceTimeBy(3_000)
        onNodeWithText("Good night!").assertIsDisplayed()
        // ... and gone 4 s after it showed.
        mainClock.advanceTimeBy(1_000)
        onNodeWithText("Good night!").assertDoesNotExist()
        onNodeWithTag("$CHAT_BUBBLE_TAG:p9").assertDoesNotExist()
        assertTrue(2L in fade.bubblesGone, "the replaced line never expired by itself")
    }

    @Test
    fun yourBubbleFloatsOverYourFeetAndAMissingSpeakerDrawsNothing() = runComposeUiTest {
        mainClock.autoAdvance = false
        setContent {
            CuteTownTheme {
                Box(Modifier.fillMaxSize()) {
                    ChatBubbles(
                        listOf(bubble(1, "p1", ChatSay.WAVE, you = true), bubble(2, "p7", ChatSay.WAVE)),
                        you = PixelPoint(100, 100),
                        others = emptyMap(),
                        atlas = Atlas.Placeholder,
                        camera = PixelPoint(0, 0),
                        unit = 2,
                        fade = ChatFade(),
                    )
                }
            }
        }
        mainClock.advanceTimeBy(100)
        onNodeWithTag("$CHAT_BUBBLE_TAG:p1").assertIsDisplayed()
        onNodeWithTag("$CHAT_BUBBLE_TAG:p7").assertDoesNotExist()
    }

    @Test
    fun aSellingBubbleHasItsPriceAndAnEmoteIsTheIconAlone() {
        val selling = ChatSaid(ChatSay.SELLING, ItemIds.TOMATO, Quality.SILVER, 45).ui()
        assertEquals("₱45", selling.price)
        assertEquals(Quality.SILVER, selling.quality)
        assertEquals("Selling tomato (silver) ₱45", selling.text)
        val wave = ChatSaid(ChatSay.WAVE).ui()
        assertEquals("Emote/Wave", wave.emote)
        assertEquals(null, wave.price)
    }

    @Test
    fun theSmallLogFadesEachLineTenSecondsAfterItCame() = runComposeUiTest {
        mainClock.autoAdvance = false
        var lines by mutableStateOf(listOf(line(1, "Mara joined the game.", grey = true)))
        var opened = 0
        val fade = ChatFade()
        setContent {
            CuteTownTheme {
                Box(Modifier.fillMaxSize()) { ChatSmallLog(lines, Atlas.Placeholder, fade, { opened++ }) }
            }
        }
        mainClock.advanceTimeBy(100)
        onNodeWithText("Mara joined the game.").assertIsDisplayed()

        // A second line 6 s in.
        mainClock.advanceTimeBy(6_000)
        lines = lines + line(2, "Mara: Thanks!")
        mainClock.advanceTimeBy(100)
        onNodeWithText("Mara: Thanks!").assertExists()

        // 10 s after the first: it fades; the second is still there.
        mainClock.advanceTimeBy(4_000)
        mainClock.advanceTimeBy(1_000)
        onNodeWithText("Mara joined the game.").assertDoesNotExist()
        onNodeWithText("Mara: Thanks!").assertExists()

        // 10 s after the second it goes too.
        mainClock.advanceTimeBy(6_000)
        onNodeWithText("Mara: Thanks!").assertDoesNotExist()
    }

    @Test
    fun aTapOnTheSmallLogOpensTheChatLog() = runComposeUiTest {
        var opened = 0
        setContent {
            CuteTownTheme {
                Box(Modifier.fillMaxSize()) {
                    ChatSmallLog(listOf(line(1, "Mara: Thanks!")), Atlas.Placeholder, ChatFade(), { opened++ })
                }
            }
        }
        onNodeWithTag(CHAT_SMALL_LOG_TAG).performClick()
        assertEquals(1, opened)
    }

    @Test
    fun linesThatWereThereWhenTheScreenOpenedAreSeededAsGone() {
        val fade = ChatFade()
        fade.seed(ChatUi(bubbles = listOf(bubble(5, "p9", ChatSay.WAVE)), recent = listOf(line(4, "x"), line(5, "y"))))
        assertEquals(setOf(5L), fade.bubblesGone.toSet())
        assertEquals(setOf(4L, 5L), fade.logGone.toSet())
    }
}
