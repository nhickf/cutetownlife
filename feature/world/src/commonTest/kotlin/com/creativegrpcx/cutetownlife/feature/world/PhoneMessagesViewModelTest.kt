package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.data.NewGame
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.Notice
import com.creativegrpcx.cutetownlife.core.sim.NoticeFrom
import com.creativegrpcx.cutetownlife.core.sim.NoticeKind
import com.creativegrpcx.cutetownlife.core.sim.unreadNotices
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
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

/** The phone's Messages app (CTL-858, D-302): the notices the night writes, a thread a sender. */
@OptIn(ExperimentalCoroutinesApi::class)
class PhoneMessagesViewModelTest {
    @BeforeTest
    fun mainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun reset() = Dispatchers.resetMain()

    private val game = FakeGameRepository()

    @BeforeTest
    fun aNewGame() = runTest { game.newGame(1, NewGame()) }

    private fun TestScope.world(): WorldViewModel {
        val viewModel = WorldViewModel(slot = 1, game = game, resources = TestMaps)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
        return viewModel
    }

    private val WorldViewModel.ui get() = state.value

    private val WorldViewModel.home get() = (ui.phone as PhoneSheet.Home).home

    private val WorldViewModel.messages get() = (ui.phone as PhoneSheet.MessagesApp).messages

    private val WorldViewModel.messagesTile get() = home.tiles.first { it.app == PhoneApp.Messages }

    private fun WorldViewModel.openMessages() {
        onAction(WorldAction.OpenPhone)
        onAction(WorldAction.OpenPhoneApp(PhoneApp.Messages))
    }

    private val storm = Notice(40, NoticeFrom.VILLAGE_HALL, NoticeKind.STORM_WARNING, listOf("TYPHOON", "42", "40"))
    private val tax = Notice(38, NoticeFrom.VILLAGE_HALL, NoticeKind.LAND_TAX_DUE, listOf("1250"))
    private val missed = Notice(39, NoticeFrom.COOPERATIVE, NoticeKind.LOAN_MISSED, listOf("300", "120", "9"))
    private val insured = Notice(40, NoticeFrom.COOPERATIVE, NoticeKind.INSURANCE_PAID, listOf("450"))

    /** Today is day 40; the inbox holds [notices] (oldest first). */
    private fun inbox(vararg notices: Notice) = game.update { state ->
        state.copy(
            date = GameDate(40),
            players = state.players.map { if (it.human) it.copy(inbox = notices.toList()) else it },
        )
    }

    private fun humanUnread(from: NoticeFrom? = null) = game.game.value!!.player.unreadNotices(from)

    @Test
    fun threadsComeFromTheInboxOneASender() = runTest {
        inbox(tax, missed, storm, insured)
        val world = world()
        world.openMessages()

        val threads = world.messages.threads
        assertEquals(listOf(NoticeFrom.VILLAGE_HALL, NoticeFrom.COOPERATIVE), threads.map { it.from })
        assertNull(world.messages.empty)
        assertNull(world.messages.open)

        val hall = threads[0]
        assertEquals("Village Hall", hall.title)
        assertEquals("V", hall.initial)
        assertEquals("Notices from the Village Hall", hall.subtitle)
        assertEquals("Rainy 12", hall.dayLabel)
        assertTrue(hall.lastLine.startsWith("Storm warning · level 2"))
        assertEquals(2, hall.unread)
        assertEquals(listOf("Rainy 10", "Rainy 12"), hall.days.map { it.label })
        assertEquals(listOf(true), hall.days.last().bubbles.map { it.unread })

        val coop = threads[1]
        assertEquals("Cooperative", coop.title)
        assertEquals("C", coop.initial)
        assertEquals("Insurance paid ₱450 for the storm.", coop.lastLine)
        assertEquals(listOf("Rainy 11", "Rainy 12"), coop.days.map { it.label })
    }

    @Test
    fun theTileBadgeCountsUnreadNotices() = runTest {
        inbox(tax, missed, storm, insured)
        val world = world()
        world.onAction(WorldAction.OpenPhone)
        assertEquals("4", world.messagesTile.badge)
        assertEquals(false, world.messagesTile.muted)
    }

    @Test
    fun openingAThreadSendsReadNoticesAndOnlyThatThreadIsRead() = runTest {
        inbox(tax, missed, storm, insured)
        val world = world()
        world.openMessages()

        world.onAction(WorldAction.OpenMessagesThread(NoticeFrom.VILLAGE_HALL))
        assertEquals(NoticeFrom.VILLAGE_HALL, world.messages.open)
        assertTrue(humanUnread(NoticeFrom.VILLAGE_HALL).isEmpty())
        assertEquals(2, humanUnread(NoticeFrom.COOPERATIVE).size, "the other thread stays unread")
        assertEquals(0, world.messages.threads.first { it.from == NoticeFrom.VILLAGE_HALL }.unread)
        assertEquals(2, world.messages.threads.first { it.from == NoticeFrom.COOPERATIVE }.unread)

        world.onAction(WorldAction.PhoneBackToHome)
        assertEquals("2", world.messagesTile.badge)

        world.onAction(WorldAction.OpenPhoneApp(PhoneApp.Messages))
        world.onAction(WorldAction.OpenMessagesThread(NoticeFrom.COOPERATIVE))
        world.onAction(WorldAction.PhoneBackToHome)
        assertNull(world.messagesTile.badge)
    }

    @Test
    fun todaysNewestNoticeIsOnTheHome() = runTest {
        inbox(tax, missed, storm, insured)
        val world = world()
        world.onAction(WorldAction.OpenPhone)
        assertEquals("Insurance paid ₱450 for the storm.", world.home.message)
        assertNull(world.home.empty)
    }

    @Test
    fun anOlderNoticeIsNotOnTheHome() = runTest {
        inbox(tax, missed)
        val world = world()
        world.onAction(WorldAction.OpenPhone)
        assertNull(world.home.message)
        assertEquals("2", world.messagesTile.badge)
    }

    @Test
    fun anEmptyInboxSaysSo() = runTest {
        inbox()
        val world = world()
        world.onAction(WorldAction.OpenPhone)
        assertNull(world.messagesTile.badge)
        assertNull(world.home.message)

        world.onAction(WorldAction.OpenPhoneApp(PhoneApp.Messages))
        assertTrue(world.messages.threads.isEmpty())
        assertEquals("No messages yet.", world.messages.empty)

        // A thread that has no notices doesn't open.
        world.onAction(WorldAction.OpenMessagesThread(NoticeFrom.COOPERATIVE))
        assertNull(world.messages.open)
    }

    @Test
    fun backGoesToTheListFirstThenHome() = runTest {
        inbox(tax, storm)
        val world = world()
        world.openMessages()
        world.onAction(WorldAction.OpenMessagesThread(NoticeFrom.VILLAGE_HALL))
        assertNotNull(world.messages.open)

        world.onAction(WorldAction.Back)
        assertTrue(world.ui.phone is PhoneSheet.MessagesApp)
        assertNull(world.messages.open)

        world.onAction(WorldAction.Back)
        assertTrue(world.ui.phone is PhoneSheet.Home)
    }
}
