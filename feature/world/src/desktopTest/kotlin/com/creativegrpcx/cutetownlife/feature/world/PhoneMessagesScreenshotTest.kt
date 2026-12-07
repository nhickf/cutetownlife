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
import com.creativegrpcx.cutetownlife.core.designsystem.SheetLayout
import com.creativegrpcx.cutetownlife.core.designsystem.ThemeMode
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Notice
import com.creativegrpcx.cutetownlife.core.sim.NoticeFrom
import com.creativegrpcx.cutetownlife.core.sim.NoticeKind
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat

/**
 * Renders the phone's Messages app (CTL-858, D-302) to docs/screenshots/CTL-858 in Light and Dusk: the thread list
 * (portrait), a conversation (portrait) and the wide side panel (threads left, conversation right). Rainy 12 with
 * notices from three days; the Cooperative's thread is unread, the Village Hall's has been read up to Rainy 11.
 */
class PhoneMessagesScreenshotTest {
    private val out = File(repoRoot(), "docs/screenshots/CTL-858").apply { mkdirs() }

    private fun repoRoot(): File {
        System.getProperty("repoRoot")?.let { return File(it) }
        var dir: File? = File("").absoluteFile
        while (dir != null && !File(dir, "docs/plan").exists()) dir = dir.parentFile
        return dir ?: File("").absoluteFile
    }

    private fun shot(name: String, width: Int = 412, height: Int = 915, content: @Composable () -> Unit) {
        for ((mode, suffix) in listOf(ThemeMode.Light to "light", ThemeMode.Dusk to "dusk")) {
            val png = ImageComposeScene(width = width, height = height, density = Density(1f)) {
                CuteTownTheme(mode = mode) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) { content() }
                }
            }.use { it.render().encodeToData(EncodedImageFormat.PNG)!!.bytes }
            val file = File(out, "$name-$suffix.png")
            file.writeBytes(png)
            assertTrue(file.length() > 0)
        }
    }

    /** The human on Rainy 12 (day 40) with a few days of notices. */
    private fun player(): Player {
        val inbox = listOf(
            Notice(38, NoticeFrom.VILLAGE_HALL, NoticeKind.LAND_TAX_DUE, listOf("1250")),
            Notice(38, NoticeFrom.VILLAGE_HALL, NoticeKind.FESTIVAL_TOMORROW, listOf("Harvest Fair")),
            Notice(39, NoticeFrom.VILLAGE_HALL, NoticeKind.CONTRACT_DELIVERED, listOf("tomato", "6", "120", "seller")),
            Notice(39, NoticeFrom.COOPERATIVE, NoticeKind.LOAN_MISSED, listOf("300", "120", "9")),
            Notice(40, NoticeFrom.VILLAGE_HALL, NoticeKind.STORM_WARNING, listOf("TYPHOON", "42", "40")),
            Notice(40, NoticeFrom.VILLAGE_HALL, NoticeKind.CONTRACT_SHORT, listOf("tomato", "4", "2", "40", "seller")),
            Notice(40, NoticeFrom.VILLAGE_HALL, NoticeKind.ORDER_ENDED, listOf("SELL", "cabbage", "5", "0")),
            Notice(40, NoticeFrom.COOPERATIVE, NoticeKind.INSURANCE_PAID, listOf("450")),
        )
        val solo = GameState.newSolo(seed = 1, role = Role.FARMER)
        val state = solo.copy(date = GameDate(40))
        return state.players.first { it.human }.copy(
            inbox = inbox,
            noticesReadUpTo = mapOf(NoticeFrom.VILLAGE_HALL to 39),
        )
    }

    @Test
    fun rendersTheThreadList() {
        val messages = phoneMessages(player(), open = null)
        assertEquals(2, messages.threads.size)
        shot("messages-list") { PhoneSheetView(PhoneSheet.MessagesApp(messages), layout = SheetLayout.Bottom) {} }
    }

    @Test
    fun rendersAConversation() {
        val messages = phoneMessages(player(), open = NoticeFrom.VILLAGE_HALL)
        assertEquals(NoticeFrom.VILLAGE_HALL, messages.open)
        shot("messages-conversation") {
            PhoneSheetView(PhoneSheet.MessagesApp(messages), layout = SheetLayout.Bottom) {}
        }
    }

    @Test
    fun rendersTheWidePanel() {
        val messages = phoneMessages(player(), open = null)
        shot("messages-landscape", width = 1280, height = 800) {
            PhoneSheetView(PhoneSheet.MessagesApp(messages), layout = SheetLayout.Side) {}
        }
    }
}
