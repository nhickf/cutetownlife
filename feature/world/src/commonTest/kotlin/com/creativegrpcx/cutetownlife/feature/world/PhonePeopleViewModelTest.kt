package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.EventFrequency
import com.creativegrpcx.cutetownlife.core.sim.Friendship
import com.creativegrpcx.cutetownlife.core.sim.GiftReaction
import com.creativegrpcx.cutetownlife.core.sim.NoticeFrom
import com.creativegrpcx.cutetownlife.core.sim.NoticeKind
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Weather
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
import com.creativegrpcx.cutetownlife.core.ui.text
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

/** The phone's People app and birthdays on the calendar, the morning card and in Messages (CTL-864, D-704, D-301). */
@OptIn(ExperimentalCoroutinesApi::class)
class PhonePeopleViewModelTest {
    @BeforeTest
    fun mainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun reset() = Dispatchers.resetMain()

    private val fake = FakeGameRepository()

    @BeforeTest
    fun openTheSlot() = runTest { fake.open(1) }

    private fun TestScope.world(): WorldViewModel {
        val viewModel = WorldViewModel(slot = 1, game = fake, resources = TestMaps)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
        return viewModel
    }

    private val WorldViewModel.ui get() = state.value
    private val WorldViewModel.people get() = (ui.phone as PhoneSheet.PeopleApp).people
    private val WorldViewModel.calendar get() = (ui.phone as PhoneSheet.CalendarApp).calendar
    private val player get() = fake.game.value!!.player

    private fun human(change: (Player) -> Player) {
        fake.update { s -> s.copy(players = s.players.map { if (it.human) change(it) else it }) }
    }

    private fun meet(villagerId: String, points: Int = 20, seen: Map<String, GiftReaction> = emptyMap()) = human {
        it.copy(friendship = it.friendship + (villagerId to Friendship(points = points, met = true, seen = seen)))
    }

    private fun WorldViewModel.openPeople() {
        onAction(WorldAction.OpenPhone)
        onAction(WorldAction.OpenPhoneApp(PhoneApp.People))
    }

    @Test
    fun thePeopleTileOpensAndListsNobodyBeforeYouMeetThem() = runTest {
        val world = world()
        world.onAction(WorldAction.OpenPhone)
        val tile = (world.ui.phone as PhoneSheet.Home).home.tiles.first { it.app == PhoneApp.People }
        assertFalse(tile.muted)
        assertEquals(10, (world.ui.phone as PhoneSheet.Home).home.tiles.size, "the home grid grows by one")

        world.onAction(WorldAction.OpenPhoneApp(PhoneApp.People))
        assertNull(world.ui.toast)
        assertEquals(PeopleTab.All, world.people.tab)
        assertTrue(world.people.rows.isEmpty())
        assertEquals(PEOPLE_EMPTY, world.people.empty)
    }

    @Test
    fun rowsAreOnlyForMetVillagersWithBirthdayAndHearts() = runTest {
        meet("mel", points = 450)
        meet("pilar", points = 20)
        human { it.copy(friendship = it.friendship + ("teddy" to Friendship(points = 0, met = false))) }
        val world = world()
        world.openPeople()
        assertEquals(listOf("pilar", "mel"), world.people.rows.map { it.villagerId }, "the roster's order, met only")
        val mel = world.people.rows.last()
        assertEquals(PersonRow("mel", "Mel", "Eatery owner", "mel", "Rainy 11", "4 of 10", 0.5f), mel)
        assertNull(world.people.empty)
    }

    @Test
    fun theTabsSplitShopsAndLeaveAiForLater() = runTest {
        meet("mel")
        meet("pilar")
        meet("ramon")
        val world = world()
        world.openPeople()
        world.onAction(WorldAction.SelectPeopleTab(PeopleTab.Shops))
        assertEquals(PeopleTab.Shops, world.people.tab)
        assertEquals(listOf("mel", "ramon"), world.people.rows.map { it.villagerId }, "Pilar keeps no shop")

        world.onAction(WorldAction.SelectPeopleTab(PeopleTab.AI))
        assertTrue(world.people.rows.isEmpty())
        assertEquals("AI neighbours come later.", world.people.empty)
    }

    @Test
    fun aProfileBelowTwoHeartsKeepsTheirDayLocked() = runTest {
        meet("teddy", points = 150)
        val world = world()
        world.openPeople()
        world.onAction(WorldAction.OpenPerson("teddy"))
        val profile = assertNotNull(world.people.open)
        assertEquals("1 of 10", profile.row.hearts)
        assertEquals("Typhoon 19", profile.row.birthday)
        assertTrue(profile.day.isEmpty())
        assertEquals(THEIR_DAY_LOCKED, profile.dayLocked)
        assertEquals(listOf(2, 4, 6, 8, 10), profile.heartEvents.map { it.hearts })
        assertEquals(
            listOf("Next", "At 4 hearts", "At 6 hearts", "At 8 hearts", "At 10 hearts"),
            profile.heartEvents.map { it.status },
        )
        assertEquals(NO_GIFTS_SEEN, profile.giftsEmpty)
        assertEquals(NO_GIFT_TODAY, profile.giftToday)
    }

    @Test
    fun aProfileFromTwoHeartsShowsWhereTheyStandAndWhen() = runTest {
        // Dry 3, a Wednesday, clear: Teddy's working day.
        fake.update { it.copy(date = GameDate(3), weather = Weather.CLEAR) }
        meet("teddy", points = 320)
        val world = world()
        world.openPeople()
        world.onAction(WorldAction.OpenPerson("teddy"))
        val profile = assertNotNull(world.people.open)
        assertEquals("3 of 10", profile.row.hearts)
        assertNull(profile.dayLocked)
        assertEquals(
            listOf(
                "At the Hardware Store, 8:00 to 12:00",
                "At the eatery, 12:00 to 13:00",
                "At the Hardware Store, 13:00 to 18:00",
                "At the plaza, 18:00 to 20:00",
            ),
            profile.day,
        )
    }

    @Test
    fun aProfileListsTheGiftsSeenAndTodaysGift() = runTest {
        meet(
            "mel",
            points = 300,
            seen = mapOf(
                ItemIds.TOMATO to GiftReaction.LOVED,
                ItemIds.RICE to GiftReaction.LIKED,
                ItemIds.CORN to GiftReaction.NEUTRAL,
            ),
        )
        human { p ->
            p.copy(friendship = p.friendship + ("mel" to p.friendship.getValue("mel").copy(giftedOn = 1)))
        }
        val world = world()
        world.openPeople()
        world.onAction(WorldAction.OpenPerson("mel"))
        val profile = assertNotNull(world.people.open)
        assertEquals(listOf("Tomato"), profile.loved)
        assertEquals(listOf("Rice"), profile.liked)
        assertTrue(profile.disliked.isEmpty(), "a neutral gift is in none of the lists")
        assertNull(profile.giftsEmpty)
        assertEquals(GIFT_GIVEN_TODAY, profile.giftToday)
    }

    @Test
    fun backGoesFromTheProfileToTheListThenHome() = runTest {
        meet("mel")
        val world = world()
        world.openPeople()
        world.onAction(WorldAction.OpenPerson("mel"))
        assertNotNull(world.people.open)
        world.onAction(WorldAction.Back)
        assertNull(world.people.open)
        world.onAction(WorldAction.Back)
        assertTrue(world.ui.phone is PhoneSheet.Home)
    }

    @Test
    fun anUnmetVillagersProfileDoesNotOpen() = runTest {
        val world = world()
        world.openPeople()
        world.onAction(WorldAction.OpenPerson("mel"))
        assertNull(world.people.open)
    }

    @Test
    fun theCalendarMarksPresentVillagersBirthdaysMetOrNot() = runTest {
        // Typhoon season holds six present birthdays: Tomas (4) and Nora (23) since CTL-920, Teddy (19), Ivy (24), Carmen
        // (26) and Paolo (27, CTL-897).
        fake.update { it.copy(date = GameDate(2 * GameDate.DAYS_PER_SEASON + 1)) }
        meet("teddy", seen = mapOf(ItemIds.CORN to GiftReaction.LOVED, ItemIds.RICE to GiftReaction.LIKED))
        val world = world()
        world.onAction(WorldAction.OpenPhone)
        world.onAction(WorldAction.OpenPhoneApp(PhoneApp.Calendar))
        val marked = world.calendar.days.filter { CalendarMark.Birthday in it.marks }.map { it.number }
        assertEquals(listOf(4, 19, 23, 24, 26, 27), marked, "the last seven are in the village since CTL-920")
        assertTrue(CalendarMark.Birthday in world.calendar.legend)

        val teddy = world.calendar.days.first { it.number == 19 }.day
        world.onAction(WorldAction.SelectCalendarDay(teddy))
        val entry = assertNotNull(world.calendar.detail).entries.single()
        assertEquals(CalendarEntryUi(CalendarEntryKind.Birthday, "Teddy's birthday", "Loves Corn"), entry)

        val carmen = world.calendar.days.first { it.number == 26 }.day
        world.onAction(WorldAction.SelectCalendarDay(carmen))
        assertEquals(
            CalendarEntryUi(CalendarEntryKind.Birthday, "Carmen's birthday"),
            assertNotNull(world.calendar.detail).entries.single(),
            "no loved gifts seen: no line",
        )
    }

    @Test
    fun theMorningCardNamesAMetVillagersBirthday() = runTest {
        // The night before Mel's birthday (Rainy 11), economy events off so no festival or event takes a line.
        fake.update {
            it.copy(
                date = GameDate(GameDate.DAYS_PER_SEASON + 10),
                tunables = it.tunables.copy(economyEvents = EventFrequency.OFF),
            )
        }
        meet("mel")
        val world = world()
        fake.act(Action.Sleep)
        world.onAction(WorldAction.DismissNight)
        val morning = assertNotNull(world.ui.morning)
        assertTrue("It's Mel's birthday today." in morning.today, morning.today.toString())
    }

    @Test
    fun noMorningLineForAnUnmetVillagersBirthday() {
        assertTrue(birthdayLines(player, GameDate(GameDate.DAYS_PER_SEASON + 11)).isEmpty())
        meet("mel")
        assertEquals(
            listOf("It's Mel's birthday today."),
            birthdayLines(player, GameDate(GameDate.DAYS_PER_SEASON + 11)),
        )
    }

    @Test
    fun theMessagesThreadShowsTheBirthdayNotice() = runTest {
        // The eve's notice arrives the morning before: sleeping on Rainy 9 brings it on Rainy 10.
        fake.update { it.copy(date = GameDate(GameDate.DAYS_PER_SEASON + 9)) }
        meet("mel")
        val world = world()
        fake.act(Action.Sleep)
        val notice = player.inbox.last { it.kind == NoticeKind.BIRTHDAY_TOMORROW }
        assertEquals("Mel's birthday is tomorrow.", notice.text())
        world.onAction(WorldAction.DismissNight)
        world.onAction(WorldAction.DismissMorning)
        world.onAction(WorldAction.OpenPhone)
        world.onAction(WorldAction.OpenPhoneApp(PhoneApp.Messages))
        world.onAction(WorldAction.OpenMessagesThread(NoticeFrom.VILLAGE_HALL))
        val thread = (world.ui.phone as PhoneSheet.MessagesApp).messages.threads
            .first { it.from == NoticeFrom.VILLAGE_HALL }
        assertTrue(thread.days.flatMap { day -> day.bubbles.map { it.text } }.contains("Mel's birthday is tomorrow."))
    }
}
