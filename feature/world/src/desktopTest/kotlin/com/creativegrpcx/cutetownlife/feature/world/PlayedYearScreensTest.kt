package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.creativegrpcx.cutetownlife.core.data.NewGame
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import com.creativegrpcx.cutetownlife.core.designsystem.LocalDesktopSheets
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.CollectionSet
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.testing.BrainPlayer
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
import com.creativegrpcx.cutetownlife.core.ui.PhotoTab
import com.creativegrpcx.cutetownlife.core.ui.VillagerLines
import java.io.File
import java.lang.reflect.Modifier
import java.util.IdentityHashMap
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail
import kotlin.time.Duration.Companion.minutes
import kotlin.time.TimeSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.jetbrains.skia.EncodedImageFormat

/**
 * CTL-1036: every screen through a played year. A [WorldViewModel] on the real engine and the real maps, its human a
 * vendor played by core:ai's brain through [BrainPlayer] (CTL-1035) on world seed 7, the neighbours playing their
 * brains each morning. After every night the cards are put away as the screen does (their own actions), then the
 * phone's home and every app the player can open, the bag's tabs, the Today sheet and the pause menu are opened and
 * closed in turn: each must build its UI state without an exception, and every string it shows must be at most
 * [MAX_LINE] characters (core:ui's line limit; the context button's label is held to its circle by
 * [ContextLabelsTest]; [PARAGRAPHS], rules text that wraps as a paragraph, are left out). 112 nights bring New Year's morning, day 113, which is checked as the others.
 *
 * Screenshots (portrait and landscape) to docs/screenshots/CTL-1036: the night summary and the morning card on each
 * season's first morning (Rainy 1, Typhoon 1, Cool 1 and New Year's Dry 1; Dry 1 of year 1 has no night before it),
 * and the phone's home on day 113.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class PlayedYearScreensTest {
    @BeforeTest
    fun mainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun reset() = Dispatchers.resetMain()

    private val game = FakeGameRepository(playNeighbors = true, worldSeed = WORLD_SEED)

    private val WorldViewModel.ui get() = state.value

    /** Every string over the limit, with where it was seen: the test's verdict lists them all at once. */
    private val tooLong = linkedSetOf<String>()

    /** The VM's state at the screenshots' moments, rendered after the year. */
    private val shots = mutableListOf<Pair<String, WorldUiState>>()

    @Test
    fun everyScreenBuildsAndFitsThroughAPlayedYear() = runTest(timeout = 10.minutes) {
        val started = TimeSource.Monotonic.markNow()
        game.newGame(SLOT, NewGame(role = Role.VENDOR))
        val world = world()
        val player = BrainPlayer(game, Role.VENDOR, seed = WORLD_SEED)
        assertNotNull(world.ui.hud, "the world opened")

        var acted = 0
        for (night in 1..NIGHTS) {
            val day = player.state.date
            player.playDay()
            acted += player.actedLastDay
            testScheduler.runCurrent()
            val morning = player.state.date
            assertEquals(GameDate(day.day + 1), morning, "the morning after $day")
            val where = "morning of ${morning.label()}"
            val sheet = assertNotNull(world.ui.night, "$where: the night summary is up")
            if (morning.dayOfSeason == 1) shots += "night-${morning.shotName()}" to world.ui
            check(where, "night summary", sheet)
            world.onAction(WorldAction.DismissNight)
            putCardsAway(world, where, morning)
            inspect(world, where)
        }

        assertTrue(acted > NIGHTS * 5, "the vendor played its year: $acted actions")
        assertEquals(GameDate(NIGHTS + 1), player.state.date, "New Year's morning")
        assertEquals(2, player.state.date.year)
        world.onAction(WorldAction.OpenPhone)
        shots += "phone-home-day-${player.state.date.day}" to world.ui
        world.onAction(WorldAction.CloseSheet)

        for ((name, state) in shots) render(name, state)
        assertTrue(tooLong.isEmpty(), "strings over $MAX_LINE characters:\n${tooLong.joinToString("\n")}")
        println("CTL-1036: $NIGHTS nights in ${started.elapsedNow()}, $acted actions, ${player.refused} refused")
    }

    private fun TestScope.world(): WorldViewModel {
        val viewModel = WorldViewModel(slot = SLOT, game = game, resources = RealMaps)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
        return viewModel
    }

    /**
     * The cards after the summary, in the screen's order, each put away by its own action; the morning card's state is
     * kept for a season's first morning.
     */
    private fun putCardsAway(world: WorldViewModel, where: String, morning: GameDate) {
        repeat(MAX_CARDS) {
            val ui = world.ui
            val (name, card, action) = when {
                ui.wake != null -> fail("$where: the wake choice is the brain's, not up after its day")

                ui.contestResults != null -> Triple(
                    "contest results",
                    ui.contestResults,
                    WorldAction.DismissContestResults,
                )

                ui.photoContestResults != null ->
                    Triple("photo contest results", ui.photoContestResults, WorldAction.DismissPhotoContestResults)

                ui.fairResults != null -> Triple("fair results", ui.fairResults, WorldAction.DismissFairResults)

                ui.electionResults != null ->
                    Triple("election results", ui.electionResults, WorldAction.DismissElectionResults)

                ui.setComplete.isNotEmpty() -> Triple("set complete", ui.setComplete, WorldAction.DismissSetComplete)

                ui.townLevelUp != null -> Triple("town level", ui.townLevelUp, WorldAction.DismissTownLevelUp)

                ui.landfall != null -> Triple("landfall", ui.landfall, WorldAction.DismissLandfall)

                ui.morning != null -> {
                    if (morning.dayOfSeason == 1) shots += "morning-${morning.shotName()}" to ui
                    Triple("morning card", ui.morning, WorldAction.DismissMorning)
                }

                // The stray waits a day, then goes (CTL-908): Not now twice, as a player who keeps no pet.
                ui.stray != null -> Triple("stray", ui.stray, WorldAction.PostponeStray)

                ui.breakdown != null -> Triple("breakdown", ui.breakdown, WorldAction.WalkItHome)

                else -> return
            }
            check(where, name, card)
            world.onAction(action)
        }
        fail("$where: the cards didn't go away: ${world.ui.night} ${world.ui.morning}")
    }

    /** Opens and closes, in turn, every screen the ticket names; each must build and fit. */
    private fun inspect(world: WorldViewModel, where: String) {
        assertNull(world.ui.night, "$where: the night is away")
        check(where, "HUD", world.ui.hud)
        check(where, "hotbar", world.ui.hotbar)
        check(where, "tip", world.ui.tip)

        world.onAction(WorldAction.OpenPhone)
        val home = assertIs<PhoneSheet.Home>(world.ui.phone, "$where: the phone's home")
        check(where, "phone home", home)
        for (tile in home.home.tiles) {
            if (tile.muted) continue
            val app = tile.app
            if (app == PhoneApp.Camera) continue
            world.onAction(WorldAction.OpenPhoneApp(app))
            val opened = assertNotNull(world.ui.phone, "$where: ${app.label} opens")
            check(where, app.label, opened)
            when (opened) {
                is PhoneSheet.MapApp -> {
                    world.onAction(WorldAction.SelectMapPlace(opened.map.places.firstOrNull()?.name))
                    check(where, "Map · place", world.ui.phone)
                    world.onAction(WorldAction.SelectMapTab(MapTab.Region))
                    check(where, "Map · Region", world.ui.phone)
                    for (place in RegionPlace.entries) {
                        world.onAction(WorldAction.SelectRegionPlace(place))
                        check(where, "Map · Region · $place", world.ui.phone)
                    }
                    world.onAction(WorldAction.SelectRegionPlace(null))
                    world.onAction(WorldAction.SelectMapTab(MapTab.Village))
                }

                is PhoneSheet.CalendarApp -> {
                    world.onAction(WorldAction.SelectCalendarDay(game.game.value!!.state.date.day))
                    check(where, "Calendar · today", world.ui.phone)
                    repeat(3) {
                        world.onAction(WorldAction.PageCalendar(1))
                        check(where, "Calendar · on", world.ui.phone)
                    }
                    repeat(3) { world.onAction(WorldAction.PageCalendar(-1)) }
                }

                is PhoneSheet.MarketApp -> {
                    for (tab in PhoneMarketTab.entries) {
                        world.onAction(WorldAction.SelectMarketTab(tab))
                        check(where, "Market board · ${tab.label}", world.ui.phone)
                    }
                    world.onAction(WorldAction.SelectMarketTab(PhoneMarketTab.Prices))
                    val market = assertIs<PhoneSheet.MarketApp>(world.ui.phone).market
                    market.rows.firstOrNull()?.let { row ->
                        world.onAction(WorldAction.SelectMarketGood(row.itemId))
                        check(where, "Market board · chart", world.ui.phone)
                        world.onAction(WorldAction.SelectMarketGood(null))
                    }
                }

                is PhoneSheet.MessagesApp -> opened.messages.threads.firstOrNull()?.let { thread ->
                    world.onAction(WorldAction.OpenMessagesThread(thread.from))
                    check(where, "Messages · ${thread.title}", world.ui.phone)
                    world.onAction(WorldAction.CloseMessagesThread)
                }

                is PhoneSheet.PeopleApp -> {
                    for (tab in PeopleTab.entries) {
                        world.onAction(WorldAction.SelectPeopleTab(tab))
                        check(where, "People · ${tab.label}", world.ui.phone)
                    }
                    world.onAction(WorldAction.SelectPeopleTab(PeopleTab.All))
                    assertIs<PhoneSheet.PeopleApp>(world.ui.phone).people.rows.firstOrNull()?.let { row ->
                        world.onAction(WorldAction.OpenPerson(row.villagerId))
                        check(where, "People · ${row.name}", world.ui.phone)
                        world.onAction(WorldAction.OpenPerson(null))
                    }
                }

                is PhoneSheet.GuideApp -> opened.guide.rows.firstOrNull {
                    it.status != GuideStatus.Locked
                }?.let { row ->
                    world.onAction(WorldAction.OpenGuideDay(row.day))
                    check(where, "Guide · day ${row.day}", world.ui.phone)
                    world.onAction(WorldAction.OpenGuideDay(null))
                }

                is PhoneSheet.CollectionApp -> for (set in CollectionSet.entries) {
                    world.onAction(WorldAction.SelectBookTab(set))
                    val book = assertIs<PhoneSheet.CollectionApp>(world.ui.phone).book
                    check(where, "Collection · $set", book)
                    book.cells.firstOrNull()?.let { cell ->
                        world.onAction(WorldAction.OpenBookEntry(cell.itemId))
                        check(where, "Collection · ${cell.itemId}", world.ui.phone)
                        world.onAction(WorldAction.OpenBookEntry(null))
                    }
                }

                is PhoneSheet.BankApp -> if (opened.bank.fund != null) {
                    world.onAction(WorldAction.OpenPhoneFundBoard)
                    check(where, "Bank · Fund board", world.ui.phone)
                    world.onAction(WorldAction.Back)
                }

                else -> Unit
            }
            world.onAction(WorldAction.PhoneBackToHome)
            assertIs<PhoneSheet.Home>(world.ui.phone, "$where: back home from ${app.label}")
        }

        // The Camera: photo mode, then the album over it.
        world.onAction(WorldAction.OpenPhoneApp(PhoneApp.Camera))
        val photo = assertNotNull(world.ui.photo, "$where: the camera opens photo mode")
        check(where, "photo mode", photo)
        for (tab in PhotoTab.entries) {
            world.onAction(WorldAction.SelectPhotoTab(tab))
            check(where, "photo mode · $tab", world.ui.photo)
        }
        world.onAction(WorldAction.OpenAlbum)
        check(where, "album", assertNotNull(world.ui.photo?.album, "$where: the album opens"))
        world.onAction(WorldAction.CloseAlbum)
        world.onAction(WorldAction.ClosePhotoMode)
        assertNull(world.ui.photo, "$where: photo mode closed")
        world.onAction(WorldAction.CloseSheet)
        assertNull(world.ui.phone, "$where: the phone closed")

        // The bag's tabs.
        world.onAction(WorldAction.OpenBag)
        for (tab in BagTab.entries) {
            world.onAction(WorldAction.ChooseBagTab(tab))
            check(where, "bag · ${tab.label}", world.ui.bag)
            check(where, "bag · ${tab.label} · skills", world.ui.skills)
            check(where, "bag · ${tab.label} · vehicle", world.ui.vehicle)
        }
        world.onAction(WorldAction.CloseSheet)
        assertNull(world.ui.bag, "$where: the bag closed")

        // The Today sheet.
        world.onAction(WorldAction.OpenGoals)
        assertTrue(world.ui.goalsOpen, "$where: Today opens")
        check(where, "Today", world.ui.today)
        check(where, "goals", world.ui.goals)
        world.onAction(WorldAction.CloseGoals)

        // The pause menu: offline, no Players.
        world.onAction(WorldAction.OpenPause)
        val pause = assertNotNull(world.ui.pause, "$where: the pause menu opens")
        assertTrue(!pause.playersButton, "$where: no Players offline")
        check(where, "pause", pause)
        world.onAction(WorldAction.OpenControls)
        check(where, "pause · controls", world.ui.pause)
        world.onAction(WorldAction.Back)
        world.onAction(WorldAction.Back)
        assertNull(world.ui.pause, "$where: the pause menu closed")
        check(where, "toast", world.ui.toast)
        world.onAction(WorldAction.ToastShown)
    }

    /** Every string [ui] shows must fit [MAX_LINE]; over-long ones are kept to report. */
    private fun check(where: String, screen: String, ui: Any?) {
        for ((path, text) in shownStrings(ui)) {
            if (PARAGRAPHS.any { it.containsMatchIn("$screen$path") }) continue
            for (line in text.lines()) {
                if (line.length > MAX_LINE) tooLong += "$screen$path (${line.length}): $line   [first: $where]"
            }
        }
    }

    private fun render(name: String, state: WorldUiState) {
        for ((suffix, size) in listOf("portrait" to (412 to 915), "landscape" to (915 to 412))) {
            // Density 1: 2 screen px per art px, as the theme's default scale (x2), so px read as dp.
            val png = ImageComposeScene(width = size.first, height = size.second, density = Density(1f)) {
                CompositionLocalProvider(LocalDesktopSheets provides false) {
                    CuteTownTheme { WorldScreen(state, onAction = {}) }
                }
            }.use { it.render().encodeToData(EncodedImageFormat.PNG)!!.bytes }
            val file = File(out, "$name-$suffix.png")
            file.writeBytes(png)
            assertTrue(file.length() > 0)
        }
    }

    private val out = File(designRepoRoot(), "docs/screenshots/CTL-1036").apply { mkdirs() }

    private fun GameDate.label() = "day $day (${season.name.lowercase()} $dayOfSeason, year $year)"

    private fun GameDate.shotName() = if (year > 1) "new-year" else season.name.lowercase()

    private companion object {
        const val SLOT = 1
        const val WORLD_SEED = 7

        /** 112 nights: New Year's morning is day 113, the 113th day of the world. */
        const val NIGHTS = 112

        const val MAX_LINE = VillagerLines.MAX_LINE
        const val MAX_CARDS = 20

        /**
         * Rules text drawn as a PixelParagraph (core:designsystem's `paragraph`, wrapped at its maxLineArtPx), not as a
         * line: Grandma Pilar's tips over the world and again in the Village Guide.
         */
        val PARAGRAPHS = listOf(Regex("^tip\\.lines\\["), Regex("\\.guide\\.open\\.tips\\["))
    }
}

/**
 * The strings a UI state holds, with a path to each: the UI's own data classes (feature:world, core:ui and the design
 * system) are walked field by field, lists, sets and maps item by item. Engine data a UI keeps for itself, the maps,
 * images and lambdas are not shown as text and are left out.
 */
internal fun shownStrings(root: Any?): List<Pair<String, String>> {
    val found = mutableListOf<Pair<String, String>>()
    val seen = IdentityHashMap<Any, Unit>()

    fun walk(value: Any?, path: String) {
        when (value) {
            null, is Number, is Boolean, is Char, is Enum<*> -> return

            is String -> found += path to value

            is CharSequence -> found += path to value.toString()

            is Iterable<*> -> value.forEachIndexed { i, item -> walk(item, "$path[$i]") }

            is Array<*> -> value.forEachIndexed { i, item -> walk(item, "$path[$i]") }

            is Map<*, *> -> value.forEach { (k, v) ->
                walk(v, "$path[$k]")
            }

            is Pair<*, *> -> {
                walk(value.first, "$path.first")
                walk(value.second, "$path.second")
            }

            else -> {
                val type = value.javaClass
                if (!type.name.startsWith(SHOWN_PACKAGES)) return
                if (type.name.startsWith(NOT_SHOWN)) return
                if (seen.put(value, Unit) != null) return
                var c: Class<*>? = type
                while (c != null && c != Any::class.java) {
                    for (field in c.declaredFields) {
                        if (Modifier.isStatic(field.modifiers) || field.isSynthetic) continue
                        if (!field.trySetAccessible()) continue
                        walk(field.get(value), "$path.${field.name}")
                    }
                    c = c.superclass
                }
            }
        }
    }
    walk(root, "")
    return found
}

private val SHOWN_PACKAGES = "com.creativegrpcx.cutetownlife."

/** The engine's data, the renderer's maps and sprites: kept by UIs, never shown as their text. */
private fun String.startsWith(prefixes: List<String>) = prefixes.any { startsWith(it) }

private val NOT_SHOWN = listOf(
    "com.creativegrpcx.cutetownlife.core.sim.",
    "com.creativegrpcx.cutetownlife.core.model.",
    "com.creativegrpcx.cutetownlife.core.render.",
    "com.creativegrpcx.cutetownlife.core.data.",
)
