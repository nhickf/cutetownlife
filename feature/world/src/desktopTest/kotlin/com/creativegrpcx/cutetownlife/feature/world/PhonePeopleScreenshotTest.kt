package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import com.creativegrpcx.cutetownlife.core.designsystem.SheetLayout
import com.creativegrpcx.cutetownlife.core.designsystem.ThemeMode
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.sim.Friendship
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.GiftReaction
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Weather
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image

/**
 * Renders the People app and birthdays on the calendar (CTL-864, D-704, D-301) to docs/screenshots/CTL-864: the list
 * (four villagers met), Teddy's profile at 3 hearts (gifts seen, his day), and the Typhoon season's calendar with
 * Teddy's and Carmen's birthdays (Teddy's selected); each in Light and Dusk, phone portrait and wide (the side panel).
 * No pack art: portraits are placeholders; the heart and the markers come from our own art sheet (v23, in git).
 */
class PhonePeopleScreenshotTest {
    private val out = File(System.getProperty("screenshotsOut") ?: "build/screenshots", "CTL-864").apply { mkdirs() }
    private val docs = File(System.getProperty("screenshotsOut") ?: "../../docs/screenshots").parentFile

    private val atlas: Atlas by lazy {
        val dir = File(docs, "design/atlas")
        val image = Image.makeFromEncoded(File(dir, "our-art-v23.png").readBytes()).toComposeImageBitmap()
        val sprites = Atlas.parse(File(dir, "our-art-v23.json").readText())
            .filterKeys { it.startsWith("Mark/") || it == "Icon/Heart" }
        Atlas(image = image, sprites = sprites)
    }

    /** Dry 3 · Year 1 at 9:20 (Typhoon 1 for the calendar), clear; Pilar, Teddy, Carmen and Mel met. */
    private fun world(date: Int = 3): Pair<GameState, Player> {
        val solo = GameState.newSolo(seed = 1, role = Role.FARMER)
        val friends = mapOf(
            "pilar" to Friendship(points = 520, met = true),
            "teddy" to Friendship(
                points = 340,
                met = true,
                giftedOn = date,
                seen = mapOf(
                    "corn" to GiftReaction.LOVED,
                    "rice" to GiftReaction.LIKED,
                    "egg" to GiftReaction.DISLIKED,
                ),
            ),
            "carmen" to Friendship(points = 60, met = true),
            "mel" to Friendship(points = 180, met = true),
        )
        val state = solo.copy(
            date = GameDate(date),
            weather = Weather.CLEAR,
            storms = emptyList(),
            players = solo.players.map {
                if (it.human) it.copy(clock = Clock.at(9, 20), friendship = friends) else it
            },
        )
        return state to state.players.first { it.human }
    }

    private fun shot(name: String, mode: ThemeMode, portrait: Boolean, content: @Composable (SheetLayout) -> Unit) {
        val (width, height) = if (portrait) 412 to 915 else 915 to 412
        val size = if (portrait) "portrait" else "wide"
        val png = ImageComposeScene(width = width, height = height, density = Density(1f)) {
            CuteTownTheme(mode = mode) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                    content(if (portrait) SheetLayout.Bottom else SheetLayout.Side)
                }
            }
        }.use { it.render(0L).encodeToData(EncodedImageFormat.PNG)!!.bytes }
        val file = File(out, "$name-${if (mode == ThemeMode.Light) "light" else "dusk"}-$size.png")
        file.writeBytes(png)
        assertTrue(file.length() > 0)
    }

    private fun eachMode(name: String, content: @Composable (SheetLayout) -> Unit) {
        for (mode in listOf(ThemeMode.Light, ThemeMode.Dusk)) {
            for (portrait in listOf(true, false)) shot(name, mode, portrait, content)
        }
    }

    @Test
    fun rendersTheList() {
        val (state, player) = world()
        val people = state.phonePeople(player, PeopleTab.All, open = null)
        assertEquals(listOf("pilar", "teddy", "carmen", "mel"), people.rows.map { it.villagerId })
        eachMode("people-list") { PhoneSheetView(PhoneSheet.PeopleApp(people), atlas, it) {} }
    }

    @Test
    fun rendersAProfileAtThreeHearts() {
        val (state, player) = world()
        val profile = assertNotNull(state.phonePeople(player, PeopleTab.All, open = "teddy").open)
        assertEquals("3 of 10", profile.row.hearts)
        assertTrue(profile.day.isNotEmpty())
        val people = state.phonePeople(player, PeopleTab.All, open = "teddy")
        eachMode("people-profile") { PhoneSheetView(PhoneSheet.PeopleApp(people), atlas, it) {} }
    }

    @Test
    fun rendersTheCalendarWithTwoBirthdays() {
        // Typhoon 1: Tomas's birthday on the 4th, Teddy's the 19th, Nora's the 23rd, Ivy's the 24th, Carmen's the 26th,
        // Paolo's the 27th (Tomas and Nora since CTL-920).
        val (state, player) = world(date = 2 * GameDate.DAYS_PER_SEASON + 1)
        val calendar = state.phoneCalendar(player, page = 0, selected = 2 * GameDate.DAYS_PER_SEASON + 19)
        assertEquals(
            listOf(4, 19, 23, 24, 26, 27),
            calendar.days.filter {
                CalendarMark.Birthday in it.marks
            }.map { it.number },
        )
        eachMode("calendar-birthdays") { PhoneSheetView(PhoneSheet.CalendarApp(calendar), atlas, it) {} }
    }
}
