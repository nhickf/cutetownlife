package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import com.creativegrpcx.cutetownlife.core.data.RunningGame
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import com.creativegrpcx.cutetownlife.core.designsystem.Primitives
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.Contract
import com.creativegrpcx.cutetownlife.core.sim.DailyGoal
import com.creativegrpcx.cutetownlife.core.sim.DailyGoalKind
import com.creativegrpcx.cutetownlife.core.sim.DailyGoals
import com.creativegrpcx.cutetownlife.core.sim.DailyReward
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.OrderSide
import com.creativegrpcx.cutetownlife.core.sim.Request
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Wholesale
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import com.creativegrpcx.cutetownlife.core.sim.wholesaleMiddle
import com.creativegrpcx.cutetownlife.core.ui.dayWeekLabel
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat

/**
 * Renders Today (CTL-880) to docs/screenshots/CTL-880, no atlas, from the engine's real state through [todayFor] and
 * the phone's own functions: the HUD chip, the Today sheet mid-day in the first season, the sheet with all three goals
 * paid after it, and the phone home's "Today in the village" card. Light, phone portrait.
 */
class TodayScreenshotTest {
    private val out = File(repoRoot(), "docs/screenshots/CTL-880").apply { mkdirs() }

    private fun repoRoot(): File {
        System.getProperty("repoRoot")?.let { return File(it) }
        var dir: File? = File("").absoluteFile
        while (dir != null && !File(dir, "docs/plan").exists()) dir = dir.parentFile
        return dir ?: File("").absoluteFile
    }

    private fun shot(name: String, width: Int = 412, height: Int = 915, content: @Composable () -> Unit) {
        val png = ImageComposeScene(width = width, height = height, density = Density(1f)) {
            CuteTownTheme { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) { content() } }
        }.use { it.render().encodeToData(EncodedImageFormat.PNG)!!.bytes }
        val file = File(out, "$name.png")
        file.writeBytes(png)
        assertTrue(file.length() > 0)
    }

    private fun running(date: Int = 9, change: (GameState) -> GameState = { it }): RunningGame {
        val start = GameState.newSolo(seed = 1, role = Role.FARMER)
        val state = change(start.copy(date = GameDate(date)))
        val me = state.players.first { it.human }
        return RunningGame(slot = 1, state = state, playerId = me.id, villageName = "San Roque")
    }

    private fun RunningGame.withHuman(
        change: (com.creativegrpcx.cutetownlife.core.sim.Player) -> com.creativegrpcx.cutetownlife.core.sim.Player,
    ) = copy(state = state.copy(players = state.players.map { if (it.human) change(it) else it }))

    private fun mixed(running: RunningGame, claimedAll: Boolean = false): RunningGame {
        val day = running.state.date.day
        val goals = if (claimedAll) {
            listOf(
                DailyGoal(DailyGoalKind.WATER_PLANTS, 4, DailyReward.XP, done = 4, claimed = true),
                DailyGoal(DailyGoalKind.TALK_VILLAGERS, 2, DailyReward.FRIENDSHIP, done = 2, claimed = true),
                DailyGoal(DailyGoalKind.WORK_SHIFT, 1, DailyReward.PESOS, done = 1, claimed = true),
            )
        } else {
            listOf(
                DailyGoal(DailyGoalKind.WATER_PLANTS, 4, DailyReward.XP, done = 2),
                DailyGoal(DailyGoalKind.TALK_VILLAGERS, 2, DailyReward.FRIENDSHIP, done = 2, claimed = true),
                DailyGoal(DailyGoalKind.WORK_SHIFT, 1, DailyReward.PESOS),
            )
        }
        return running.withHuman { it.copy(daily = DailyGoals(day, goals, bonusClaimed = claimedAll)) }
    }

    @Test
    fun rendersTheChip() {
        val running = mixed(running())
        val today = assertNotNull(todayFor(running))
        assertEquals("Today 1/3", today.chip)
        val hud = HudUi(
            time = Clock.at(9, 40).toString(),
            afterMidnight = false,
            date = running.state.date.dayWeekLabel,
            weather = WeatherIcon.Clear,
            cash = "₱3,000",
            stamina = 80,
            maxStamina = 100,
        )
        shot("today-chip") {
            Box(Modifier.fillMaxSize().background(Primitives.Leaf500).padding(8.dp)) {
                Column(
                    Modifier.align(Alignment.TopStart),
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(4.dp),
                ) {
                    HudClock(hud)
                    TodayChip(today, {})
                }
                Row(Modifier.align(Alignment.TopEnd)) { HudStatus(hud, {}) }
            }
        }
    }

    @Test
    fun rendersTheSheetMidDay() {
        val today = assertNotNull(todayFor(mixed(running())))
        assertNotNull(today.season)
        assertEquals("All three: +₱250", today.bonus)
        shot("today-sheet") {
            Box(Modifier.fillMaxSize().background(Primitives.Leaf500)) { TodaySheet(today) {} }
        }
    }

    @Test
    fun rendersTheSheetAllDone() {
        val base = mixed(running(), claimedAll = true).withHuman { it.copy(goalGiftClaimed = true) }
        val today = assertNotNull(todayFor(base))
        assertEquals("Today ✓", today.chip)
        assertEquals("Bonus paid", today.bonus)
        assertEquals(null, today.season)
        shot("today-sheet-all-done") {
            Box(Modifier.fillMaxSize().background(Primitives.Leaf500)) { TodaySheet(today) {} }
        }
    }

    @Test
    fun rendersThePhoneHomeCard() {
        // Payday (day 15): three requests on the board, one of mine due today, a tomato spike, a delivery due tonight.
        val state = running(date = 15) { s ->
            val me = s.players.first { it.human }
            val other = s.players.first { !it.human }.id
            fun request(id: Int, taken: String? = null, due: Int = 17) = Request(
                id,
                requester = "mel",
                itemId = "tomato",
                count = 3,
                pay = 100,
                postedOn = 14,
                dueDay = due,
                takenBy = taken,
            )
            val good = Wholesale.goods(s.tunables).sorted().first()
            val now = s.wholesaleMiddle(good)
            s.copy(
                requests = listOf(request(1), request(2), request(3, taken = me.id, due = 15)),
                nextRequestId = 4,
                middleHistory = mapOf(good to listOf(now * 78 / 100, now)),
                contracts = listOf(
                    Contract(
                        id = 1, offeredBy = me.id, side = OrderSide.SELL, itemId = "tomato", kgPerDay = 6, price = 30,
                        days = 14, startsIn = 1, offeredOn = 10, signedBy = other, firstDay = 12,
                    ),
                ),
            )
        }.state
        val me = state.players.first { it.human }
        val home = state.phoneHome(me, unread = false)
        assertTrue(home.village.size >= 4, home.village.toString())
        shot("phone-today-in-the-village") { PhoneSheetView(PhoneSheet.Home(home)) {} }
    }
}
