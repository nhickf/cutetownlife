package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import com.creativegrpcx.cutetownlife.core.designsystem.Primitives
import com.creativegrpcx.cutetownlife.core.designsystem.SheetLayout
import com.creativegrpcx.cutetownlife.core.designsystem.ThemeMode
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Plaque
import com.creativegrpcx.cutetownlife.core.sim.PlayerAction
import com.creativegrpcx.cutetownlife.core.sim.Rank
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import com.creativegrpcx.cutetownlife.core.sim.reduce
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat

/**
 * Renders ranks by net worth (CTL-994) to docs/screenshots/CTL-994 from the engine's real night: the morning card the
 * night a player became Village Tycoon, and the Hall of Fame with the Tycoon plaque held; Light and Dusk, portrait
 * (412 x 915) and landscape (915 x 412). Placeholder art only.
 */
class RanksScreenshotTest {
    private val out = File(designRepoRoot(), "docs/screenshots/CTL-994").apply { mkdirs() }

    /** A farmer with ₱1,200,000 on day 40, after the night: Village Tycoon with the plaque. */
    private val after: GameState = run {
        val start = GameState.newSolo(seed = 1, role = Role.FARMER).copy(date = GameDate(40))
        val rich = start.copy(players = start.players.map { if (it.human) it.copy(cash = 1_200_000) else it })
        rich.players.fold(rich) { s, p -> reduce(s, PlayerAction(p.id, Action.Sleep)).state }
    }

    private fun shot(name: String, content: @Composable (SheetLayout) -> Unit) {
        for ((modeName, mode) in listOf("light" to ThemeMode.Light, "dusk" to ThemeMode.Dusk)) {
            for ((orient, size) in listOf("portrait" to (412 to 915), "landscape" to (915 to 412))) {
                val layout = if (orient == "portrait") SheetLayout.Bottom else SheetLayout.Side
                val png = ImageComposeScene(width = size.first, height = size.second, density = Density(1f)) {
                    CuteTownTheme(mode = mode) {
                        Box(
                            Modifier.fillMaxSize().background(Primitives.Leaf500),
                            contentAlignment = Alignment.BottomCenter,
                        ) { content(layout) }
                    }
                }.use { it.render(0L).encodeToData(EncodedImageFormat.PNG)!!.bytes }
                val file = File(out, "$name-$modeName-$orient.png")
                file.writeBytes(png)
                assertTrue(file.length() > 0)
            }
        }
    }

    @Test
    fun morningCardAsVillageTycoon() {
        val me = after.players.first { it.human }
        assertEquals(Rank.VILLAGE_TYCOON, me.rank)
        val night = after.lastNight!!.players.first { it.playerId == me.id }
        val card = MorningCard("Dry 13 · Sat", WeatherIcon.Clear, "Clear all day", listOf("Payday is tomorrow."))
            .withPlaques(night.plaques - Plaque.TYCOON)
            .withRankUp(night.rankUp, after.tunables)
        assertEquals("Net worth ₱1,000,000. A plaque goes up in the Hall of Fame.", card.today.first())
        shot("morning-tycoon") { MorningCardPanel(card, {}, Modifier.padding(8.dp)) }
    }

    @Test
    fun hallOfFameWithTycoonHeld() {
        val me = after.players.first { it.human }
        assertTrue(Plaque.TYCOON in me.plaques)
        // The Tycoon plaque opened: its holder and day (the row sits below the fold on a phone).
        val open = after.hallOfFameSheet(me, HallOfFameView(HallTab.Everyone, Plaque.TYCOON))
        shot("hall-tycoon") { layout -> HallOfFameSheetView(open, {}, layout) }
        // The row itself is a normal one now (it sits below the fold on a phone, so it is checked, not shot).
        val row = after.hallOfFameSheet(me, HallOfFameView(HallTab.Yours)).rows.first { it.plaque == Plaque.TYCOON }
        assertTrue(row.held && !row.comingLater, row.toString())
    }
}
