package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.creativegrpcx.cutetownlife.core.data.RunningGame
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import com.creativegrpcx.cutetownlife.core.designsystem.Primitives
import com.creativegrpcx.cutetownlife.core.designsystem.SheetLayout
import com.creativegrpcx.cutetownlife.core.designsystem.ThemeMode
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Job
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.PlayerAction
import com.creativegrpcx.cutetownlife.core.sim.Post
import com.creativegrpcx.cutetownlife.core.sim.reduce
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat

/**
 * Renders the public posts on screen (CTL-968) to docs/screenshots/CTL-968 from the engine's real state: the Offices
 * sheet's Posts section (to apply, and holding the Watch), the jobs board with the Watch patrol's card first, and the
 * night summary's Fund pay line with the Watch's village line; each in Light and Dusk, phone portrait and landscape.
 */
class PostsCtl968ScreenshotTest {
    private val out = File(System.getProperty("screenshotsOut") ?: "build/screenshots", "CTL-968").apply { mkdirs() }

    /** A farmer on day 40 at 10:00 with reputation 6 and a Village Fund of ₱10,000. */
    private fun world(change: (Player) -> Player = { it }): Pair<GameState, Player> {
        val start = GameState.newFarmer(seed = 1).copy(date = GameDate(40), villageFund = 10_000)
        val human = change(
            start.players.first { it.human }.copy(clock = Clock.at(10, 0), stamina = 100, reputation = 6),
        )
        return start.copy(players = start.players.map { if (it.id == human.id) human else it }) to human
    }

    private val GameState.human: Player get() = players.first { it.human }

    private fun act(state: GameState, action: Action): GameState {
        val outcome = reduce(state, PlayerAction(state.human.id, action))
        assertNull(outcome.rejection, "$action")
        return outcome.state
    }

    private fun shot(
        name: String,
        mode: ThemeMode,
        portrait: Boolean,
        tall: Boolean,
        content: @Composable (SheetLayout) -> Unit,
    ) {
        val (width, height) = if (portrait) 412 to (if (tall) 1400 else 915) else 915 to (if (tall) 1100 else 412)
        val png = ImageComposeScene(width = width, height = height, density = Density(1f)) {
            CuteTownTheme(mode = mode) {
                Box(Modifier.fillMaxSize().background(Primitives.Leaf500), contentAlignment = Alignment.BottomCenter) {
                    content(if (portrait) SheetLayout.Bottom else SheetLayout.Side)
                }
            }
        }.use { it.render(0L).encodeToData(EncodedImageFormat.PNG)!!.bytes }
        val file = File(
            out,
            "$name-${if (mode == ThemeMode.Light) "light" else "dusk"}-${if (portrait) "portrait" else "landscape"}.png",
        )
        file.writeBytes(png)
        assertTrue(file.length() > 0)
    }

    private fun eachMode(name: String, tall: Boolean = false, content: @Composable (SheetLayout) -> Unit) {
        for (mode in listOf(ThemeMode.Light, ThemeMode.Dusk)) {
            for (portrait in listOf(true, false)) shot(name, mode, portrait, tall, content)
        }
    }

    @Test
    fun officesPostsToApply() {
        val (state, player) = world()
        val offices = state.officesSheet(player, OfficesView())
        assertEquals(listOf(Post.WATCH, Post.HEALTH_WORKER), offices.posts.map { it.post })
        assertTrue(offices.posts.all { it.apply?.enabled == true })
        eachMode("offices-posts-apply", tall = true) { OfficesSheetView(offices, it) {} }
    }

    @Test
    fun officesPostsHoldingTheWatch() {
        val (start, _) = world()
        val state = act(start, Action.ApplyForPost(Post.WATCH))
        val offices = state.officesSheet(state.human, OfficesView())
        val watch = offices.posts.single { it.post == Post.WATCH }
        assertEquals("Tomas and you", watch.holders)
        assertNotNull(watch.leave)
        eachMode("offices-posts-watch", tall = true) { OfficesSheetView(offices, it) {} }
        eachMode("leave-post-dialog") { LeavePostDialog(LeavePostUi(Post.WATCH)) {} }
    }

    @Test
    fun jobsBoardWithThePostCard() {
        val (state, player) = world { it.copy(post = Post.WATCH, clock = Clock.at(17, 30)) }
        val board = state.jobsBoard(player)
        assertEquals(Job.WATCH_PATROL, board.post?.job)
        eachMode("jobs-board-post", tall = true) { JobsSheet(board, layout = it) {} }
    }

    @Test
    fun nightSummaryWithTheFundPay() {
        val (start, _) = world { it.copy(post = Post.WATCH, clock = Clock.at(18, 0)) }
        val evening = act(start, Action.WorkShift(Job.WATCH_PATROL))
        val morning = act(evening, Action.Sleep)
        val running = RunningGame(1, morning, morning.human.id, "Bagong Nayon")
        val sheet = nightSheet(assertNotNull(morning.lastNight), evening.human, running)
        assertTrue(sheet.today.any { it.label == "Watch shift (Fund)" })
        assertTrue(sheet.village.any { it.label == "The Watch was on duty: no thefts tonight." })
        eachMode("night-fund-pay", tall = true) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { NightSummaryPanel(sheet, {}) }
        }
    }
}
