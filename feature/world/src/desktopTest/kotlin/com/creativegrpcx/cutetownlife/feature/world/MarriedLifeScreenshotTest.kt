package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import com.creativegrpcx.cutetownlife.core.designsystem.Primitives
import com.creativegrpcx.cutetownlife.core.designsystem.SheetLayout
import com.creativegrpcx.cutetownlife.core.designsystem.ThemeMode
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.sim.Chore
import com.creativegrpcx.cutetownlife.core.sim.ChoreResult
import com.creativegrpcx.cutetownlife.core.sim.Friendship
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.MorningSummary
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Plot
import com.creativegrpcx.cutetownlife.core.sim.RingTier
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Spouse
import com.creativegrpcx.cutetownlife.core.sim.Weather
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image

/**
 * Renders married life on screen (CTL-906, D-1303) to docs/screenshots/CTL-906: the spouse's talk box with Chore, the
 * chore sheet (Feed the animals Disabled "No animals"), the morning card with the chore line, the spouse's People
 * profile with the chore and Separate, and the separation card; each in Light and Dusk, phone portrait and landscape.
 * No pack art: characters are placeholders; the heart comes from our own art sheet (v27, in git).
 */
class MarriedLifeScreenshotTest {
    private val out = File(System.getProperty("screenshotsOut") ?: "build/screenshots", "CTL-906").apply { mkdirs() }
    private val docs = File(System.getProperty("screenshotsOut") ?: "../../docs/screenshots").parentFile

    private val atlas: Atlas by lazy {
        val dir = File(docs, "design/atlas")
        val image = Image.makeFromEncoded(File(dir, "our-art-v27.png").readBytes()).toComposeImageBitmap()
        val sprites = Atlas.parse(File(dir, "our-art-v27.json").readText())
            .filterKeys { it.startsWith("Emote/") || it.startsWith("Mark/") || it == "Icon/Heart" }
        Atlas(image = image, sprites = sprites)
    }

    /** Year 1, 41st day, clear, at [clock]: married to Ivy since day 30, moved in, four plots planted, no animals. */
    private fun world(clock: Clock = Clock.at(8, 30), chore: Chore? = Chore.WATER_CROPS): Pair<GameState, Player> {
        val solo = GameState.newSolo(seed = 1, role = Role.FARMER)
        val today = GameDate(41)
        val state = solo.copy(
            date = today,
            weather = Weather.CLEAR,
            storms = emptyList(),
            players = solo.players.map {
                if (!it.human) return@map it
                it.copy(
                    clock = clock,
                    cash = 3_000,
                    animals = emptyList(),
                    plots = it.plots.mapIndexed { index, plot ->
                        if (index < 4) Plot.Growing(ItemIds.TOMATO, 2, false, 10, 20, 0) else plot
                    },
                    friendship = mapOf(
                        "ivy" to Friendship(
                            points = 1_000,
                            met = true,
                            talkedOn = today.day,
                            heartEventsSeen = setOf(2, 4, 6, 8, 10),
                            married = true,
                        ),
                        "pilar" to Friendship(points = 300, met = true),
                    ),
                    spouse = Spouse("ivy", since = GameDate(30), RingTier.FINE, movedIn = true, chore, true),
                    morning = MorningSummary(today, ChoreResult(Chore.WATER_CROPS, done = 4)),
                )
            },
        )
        return state to state.players.first { it.human }
    }

    private fun shot(
        name: String,
        mode: ThemeMode,
        portrait: Boolean,
        tall: Boolean,
        content: @Composable (SheetLayout) -> Unit,
    ) {
        val (width, height) = if (portrait) 412 to (if (tall) 1500 else 915) else 915 to (if (tall) 1100 else 412)
        val size = if (portrait) "portrait" else "landscape"
        val png = ImageComposeScene(width = width, height = height, density = Density(1f)) {
            CuteTownTheme(mode = mode) {
                Box(Modifier.fillMaxSize().background(Primitives.Leaf500), contentAlignment = Alignment.BottomCenter) {
                    content(if (portrait) SheetLayout.Bottom else SheetLayout.Side)
                }
            }
        }.use { it.render(0L).encodeToData(EncodedImageFormat.PNG)!!.bytes }
        val file = File(out, "$name-${if (mode == ThemeMode.Light) "light" else "dusk"}-$size.png")
        file.writeBytes(png)
        assertTrue(file.length() > 0)
    }

    private fun eachMode(name: String, tall: Boolean = false, content: @Composable (SheetLayout) -> Unit) {
        for (mode in listOf(ThemeMode.Light, ThemeMode.Dusk)) {
            for (portrait in listOf(true, false)) shot(name, mode, portrait, tall, content)
        }
    }

    @Test
    fun spouseTalkBox() {
        val (state, player) = world()
        val talk = assertNotNull(state.talkUi(player, "ivy", counter = null, reaction = null))
        assertEquals("Chore", talk.chore)
        assertEquals("Married", talk.bond)
        eachMode("talk-spouse") { TalkBox(talk, atlas, {}, Modifier.padding(8.dp)) }
    }

    @Test
    fun choreSheet() {
        val (state, player) = world()
        val sheet = assertNotNull(state.choreSheet(player, "ivy", selected = null, everyDay = null))
        assertEquals("No animals", sheet.options.last().blocked)
        assertEquals("Tomorrow at 6:00", sheet.runs)
        eachMode("chore-sheet") { ChoreSheetView(sheet, {}, it) }
    }

    @Test
    fun morningCardWithTheChore() {
        val (state, player) = world()
        val card = MorningCard(
            title = "Dry 13 · Sat",
            weather = WeatherIcon.Clear,
            weatherLine = "Clear all day",
            today = emptyList(),
        ).withChore(player, state.date)
        assertTrue(card.today.first().startsWith("Ivy: "))
        eachMode("morning-chore") { MorningCardPanel(card, {}, Modifier.padding(8.dp)) }
    }

    @Test
    fun spouseProfile() {
        val (state, player) = world()
        val people = state.phonePeople(player, PeopleTab.All, open = "ivy")
        val profile = assertNotNull(people.open)
        assertEquals("Separate", profile.separate)
        assertEquals("Chore: Water the crops · every day", profile.datingLines.last())
        eachMode("people-spouse", tall = true) { PhoneSheetView(PhoneSheet.PeopleApp(people), atlas, it) {} }
    }

    @Test
    fun separationCard() {
        val card = assertNotNull(separateUi("ivy"))
        eachMode("separate-card") { SeparateDialog(card) {} }
    }
}
