package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.data.GameRepository
import com.creativegrpcx.cutetownlife.core.designsystem.ToastType
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Season
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Friendship
import com.creativegrpcx.cutetownlife.core.sim.GiftReaction
import com.creativegrpcx.cutetownlife.core.sim.Outcome
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Quality
import com.creativegrpcx.cutetownlife.core.sim.Rejection
import com.creativegrpcx.cutetownlife.core.sim.Weather
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
import com.creativegrpcx.cutetownlife.core.ui.villagerLines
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

/** Talk and gifts through the world screen, on the real engine (CTL-863, D-701, D-703). */
@OptIn(ExperimentalCoroutinesApi::class)
class TalkViewModelTest {
    @BeforeTest
    fun mainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun reset() = Dispatchers.resetMain()

    /** The fake repository, recording every action the screen sends the engine. */
    private class Recording(private val fake: FakeGameRepository) : GameRepository by fake {
        val sent = mutableListOf<Action>()

        override suspend fun act(action: Action): Outcome? {
            // Today's auto-claim (CTL-880) is not what these tests send.
            if (action !is Action.ClaimDailyGoal) sent += action
            return fake.act(action)
        }
    }

    private val fake = FakeGameRepository()
    private val game = Recording(fake)

    @BeforeTest
    fun openTheSlot() = runTest { fake.open(1) }

    private fun TestScope.world(): WorldViewModel {
        val viewModel = WorldViewModel(slot = 1, game = game, resources = TestMaps)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
        return viewModel
    }

    private val WorldViewModel.ui get() = state.value
    private val player get() = fake.game.value!!.player
    private val engine get() = fake.game.value!!.state

    private fun human(change: (Player) -> Player) {
        fake.update { s -> s.copy(players = s.players.map { if (it.human) change(it) else it }) }
    }

    /** Puts [count] of [itemId] of [quality] in the bag. */
    private fun hold(itemId: String, count: Long = 2, quality: Quality = Quality.NORMAL) =
        human { it.copy(inventory = it.inventory.add(itemId, count, engine.date, quality)) }

    private fun friendWith(villagerId: String, friendship: Friendship) =
        human { it.copy(friendship = it.friendship + (villagerId to friendship)) }

    /** Waits until [hour]:00 on the day (the day starts at 05:00). */
    private suspend fun waitUntil(hour: Int, minute: Int = 0) {
        fake.act(Action.Wait((hour - 5) * 60 + minute - player.clock.minutes))
        game.sent.clear()
    }

    /** 08:00, standing beside Grandma Pilar (she stands at tile (3, 3)). */
    private suspend fun TestScope.besidePilar(): WorldViewModel {
        waitUntil(8)
        val world = world()
        world.onAction(WorldAction.Moved(Tile(2, 3)))
        return world
    }

    /** 09:00 at the Hardware Store's counter. */
    private suspend fun TestScope.atTeddy(): WorldViewModel {
        waitUntil(9)
        val world = world()
        world.onAction(WorldAction.Moved(STORE_DOOR))
        return world
    }

    /** 08:00 at the eatery's counter. */
    private suspend fun TestScope.atMel(): WorldViewModel {
        waitUntil(8)
        val world = world()
        world.onAction(WorldAction.Moved(EATERY_DOOR))
        return world
    }

    private fun WorldViewModel.sendGift(tab: GiftTab, itemId: String, quality: Quality = Quality.NORMAL) {
        onAction(WorldAction.OpenGift)
        onAction(WorldAction.ChooseGiftTab(tab))
        onAction(WorldAction.SelectGift(itemId, quality))
        onAction(WorldAction.GiveSelectedGift)
    }

    @Test
    fun aCounterTalkBoxHasTeddysNameRoleHeartsAndShop() = runTest {
        val world = atTeddy()
        assertEquals(Verb.Talk, world.ui.inReach?.verb, "an open counter reads Talk")
        world.onAction(WorldAction.Use)
        val talk = assertNotNull(world.ui.talk)
        assertEquals("teddy", talk.villagerId)
        assertEquals("Teddy", talk.name)
        assertEquals("Hardware Store owner", talk.role)
        assertEquals("teddy", talk.look)
        assertEquals("Shop", talk.shop)
        assertEquals("0 of 10", talk.hearts, "the day's first talk gave 20 of the 100 points to the first heart")
        assertEquals(0.2f, talk.heartProgress)
        assertTrue(talk.gift)
        assertEquals(villagerLines("teddy")?.clear, talk.line)

        world.onAction(WorldAction.Shop)
        assertNull(world.ui.talk)
        assertNotNull(world.ui.store)
    }

    @Test
    fun pilarsTalkBoxHasNoShop() = runTest {
        val world = besidePilar()
        val reach = assertNotNull(world.ui.inReach)
        assertEquals(Verb.Talk, reach.verb)
        assertEquals("pilar", reach.interactable?.villagerId)
        world.onAction(WorldAction.Use)
        val talk = assertNotNull(world.ui.talk)
        assertEquals("Grandma Pilar", talk.name)
        assertEquals("Chapel caretaker", talk.role)
        assertEquals("pilar", talk.look)
        assertNull(talk.shop)
        assertNull(talk.counter)
        assertTrue(talk.gift)
        assertEquals(villagerLines("pilar")?.clear, talk.line)

        world.onAction(WorldAction.Shop)
        assertNotNull(world.ui.talk, "Shop does nothing away from a counter")
        world.onAction(WorldAction.CloseSheet)
        assertNull(world.ui.talk)
    }

    @Test
    fun aTapOnAVillagerBesideYouTalksToThem() = runTest {
        val world = besidePilar()
        world.onAction(WorldAction.UseAt(Tile(3, 3)))
        assertEquals("pilar", world.ui.talk?.villagerId)
        assertEquals(listOf<Action>(Action.Talk("pilar")), game.sent)
    }

    @Test
    fun talkIsSentOnceADay() = runTest {
        val world = besidePilar()
        world.onAction(WorldAction.Use)
        world.onAction(WorldAction.CloseSheet)
        world.onAction(WorldAction.Use)
        assertNotNull(world.ui.talk)
        assertEquals(listOf<Action>(Action.Talk("pilar")), game.sent, "the second open the same day sends nothing")
        assertEquals(20, player.friendship.getValue("pilar").points)

        // The next morning the first talk counts again.
        world.onAction(WorldAction.CloseSheet)
        fake.update { it.copy(date = GameDate(it.date.day + 1)) }
        game.sent.clear()
        world.onAction(WorldAction.Use)
        assertEquals(listOf<Action>(Action.Talk("pilar")), game.sent)
    }

    @Test
    fun pilarStandsOnlyBetween0700And1700() = runTest {
        val world = world()
        world.onAction(WorldAction.Moved(Tile(2, 3)))
        waitUntil(6, 55)
        assertTrue(world.ui.clerks.none { it.villagerId == "pilar" })
        assertNull(world.ui.inReach, "nobody is there before seven")

        waitUntil(7)
        val pilar = assertNotNull(world.ui.clerks.singleOrNull { it.villagerId == "pilar" })
        assertTrue(pilar.standing)
        assertEquals("Grandma Pilar", pilar.name)
        assertEquals("pilar", pilar.look)
        assertEquals(world.ui.map?.spawns?.get("pilar"), pilar.at)
        assertEquals(Verb.Talk, world.ui.inReach?.verb)

        waitUntil(16, 59)
        assertEquals(Verb.Talk, world.ui.inReach?.verb)
        waitUntil(17)
        assertTrue(world.ui.clerks.none { it.villagerId == "pilar" })
        // CTL-878: the evening gathering fills the plaza around her spot, but she has gone home.
        assertTrue(world.ui.inReach?.interactable?.villagerId != "pilar")
    }

    @Test
    fun ramonAndJoelStandInTheEnginesForgeAndJunkshopHours() = runTest {
        val world = world()
        val posts = mapOf("ramon" to world.ui.map?.spawns?.get("ramon"), "joel" to world.ui.map?.spawns?.get("joel"))
        fun atPost() = world.ui.clerks.filter { posts[it.villagerId] == it.at }.map { it.villagerId }.toSet()
        waitUntil(7, 59)
        assertTrue(world.ui.clerks.none { it.villagerId == "ramon" || it.villagerId == "joel" })
        waitUntil(8)
        // Ivy stands at her post too (CTL-900: TestMaps' `ivy` spawn).
        assertEquals(setOf("pilar", "ramon", "joel", "ivy"), world.ui.clerks.map { it.villagerId }.toSet())
        assertEquals(setOf("ramon", "joel"), atPost())
        // CTL-878: at 17:00 they leave their posts for the plaza (their schedule), so neither stands at it.
        waitUntil(17)
        assertEquals(emptySet(), atPost())
    }

    @Test
    fun aVillagerOutOfReachIsNotTalkedTo() = runTest {
        waitUntil(8)
        val world = world()
        world.onAction(WorldAction.Moved(Tile(1, 2)))
        assertNull(world.ui.inReach)
        world.onAction(WorldAction.UseAt(Tile(3, 3)))
        assertNull(world.ui.talk)
    }

    @Test
    fun theLineFollowsTheDayAndTheStorm() = runTest {
        // CTL-878: rain moves Pilar indoors (the Village Hall), so the rainy line is checked at Teddy's counter.
        fake.update { it.copy(weather = Weather.RAIN) }
        val world = atTeddy()
        world.onAction(WorldAction.Use)
        assertEquals(villagerLines("teddy")?.rainy, world.ui.talk?.line)
    }

    @Test
    fun giftIsHiddenAfterAGiftAndTheLineSaysAgain() = runTest {
        hold(ItemIds.STONE)
        val world = besidePilar()
        world.onAction(WorldAction.Use)
        assertTrue(assertNotNull(world.ui.talk).gift)
        world.sendGift(GiftTab.Mining, ItemIds.STONE)
        val talk = assertNotNull(world.ui.talk)
        assertFalse(talk.gift, "one gift a day")
        assertNull(world.ui.gift, "back in the talk box")
        assertEquals(1, player.inventory.count(ItemIds.STONE))

        world.onAction(WorldAction.CloseSheet)
        world.onAction(WorldAction.Use)
        val again = assertNotNull(world.ui.talk)
        assertFalse(again.gift)
        assertNull(again.reaction)
        assertEquals(villagerLines("pilar")?.again, again.line)
    }

    @Test
    fun thePickerTitlesTabsAndHoldsWhatTheBagHolds() = runTest {
        hold(ItemIds.TOMATO, 3)
        hold(ItemIds.EGG, 1, Quality.GOLD)
        hold(ItemIds.FRUIT_SHAKE, 1)
        val world = besidePilar()
        world.onAction(WorldAction.Use)
        world.onAction(WorldAction.OpenGift)
        val picker = assertNotNull(world.ui.gift)
        assertEquals("A gift for Grandma Pilar", picker.title)
        assertEquals(GiftTab.Goods, picker.tab)
        assertEquals(
            listOf(ItemIds.TOMATO to Quality.NORMAL, ItemIds.EGG to Quality.GOLD),
            picker.cells.map { it.itemId to it.quality },
        )
        assertEquals(3, picker.cells.first().count)
        assertNull(picker.banner)
        assertNull(picker.seen)

        world.onAction(WorldAction.ChooseGiftTab(GiftTab.Food))
        assertEquals(listOf(ItemIds.FRUIT_SHAKE), world.ui.gift?.cells?.map { it.itemId })
        world.onAction(WorldAction.ChooseGiftTab(GiftTab.Mining))
        assertEquals("Nothing here in your bag.", world.ui.gift?.empty)

        world.onAction(WorldAction.Back)
        assertNull(world.ui.gift, "Back goes to the talk box first")
        assertNotNull(world.ui.talk)
    }

    @Test
    fun onTheirBirthdayThePickerShowsTheBanner() = runTest {
        val cool = Season.entries.indexOf(Season.COOL)
        fake.update { it.copy(date = GameDate(cool * GameDate.DAYS_PER_SEASON + 16)) }
        hold(ItemIds.AMETHYST)
        friendWith("pilar", Friendship(points = 300, met = true, seen = mapOf(ItemIds.AMETHYST to GiftReaction.LOVED)))
        val world = besidePilar()
        world.onAction(WorldAction.Use)
        assertEquals(villagerLines("pilar")?.birthday, world.ui.talk?.line)
        world.onAction(WorldAction.OpenGift)
        assertEquals("Her birthday today: a gift counts double", world.ui.gift?.banner)

        // A birthday gift counts double: a loved one is 160 points, +1.6 hearts.
        world.onAction(WorldAction.ChooseGiftTab(GiftTab.Mining))
        world.onAction(WorldAction.GiveSelectedGift)
        assertEquals("+1.6", world.ui.talk?.reaction?.heartsChange)
    }

    @Test
    fun theSelectedItemsLineSaysWhatYouSawLastTime() = runTest {
        hold(ItemIds.AMETHYST)
        hold(ItemIds.STONE)
        hold(ItemIds.CLAY)
        hold(ItemIds.COAL)
        friendWith(
            "pilar",
            Friendship(
                met = true,
                seen = mapOf(
                    ItemIds.AMETHYST to GiftReaction.LOVED,
                    ItemIds.STONE to GiftReaction.NEUTRAL,
                    ItemIds.CLAY to GiftReaction.DISLIKED,
                ),
            ),
        )
        val world = besidePilar()
        world.onAction(WorldAction.Use)
        world.onAction(WorldAction.OpenGift)
        world.onAction(WorldAction.ChooseGiftTab(GiftTab.Mining))
        fun seen(itemId: String): String? {
            world.onAction(WorldAction.SelectGift(itemId, Quality.NORMAL))
            return world.ui.gift?.seen
        }
        assertEquals("Loved last time", seen(ItemIds.AMETHYST))
        assertEquals("Just a thank-you last time", seen(ItemIds.STONE))
        assertEquals("Disliked last time", seen(ItemIds.CLAY))
        assertNull(seen(ItemIds.COAL), "never given: no line")
        friendWith("pilar", Friendship(met = true, seen = mapOf(ItemIds.COAL to GiftReaction.LIKED)))
        assertEquals("Liked last time", seen(ItemIds.COAL))
    }

    @Test
    fun aLovedGiftPopsTheLoveEmoteAndRaisesTheHearts() = runTest {
        hold(ItemIds.AMETHYST)
        val world = besidePilar()
        world.onAction(WorldAction.Use)
        world.sendGift(GiftTab.Mining, ItemIds.AMETHYST)
        assertEquals(Action.GiveGift("pilar", ItemIds.AMETHYST, Quality.NORMAL), game.sent.last())
        val reaction = assertNotNull(world.ui.talk?.reaction)
        assertEquals(GiftReaction.LOVED, reaction.reaction)
        assertEquals("Emote/Love", reaction.emote)
        assertEquals("+0.8", reaction.heartsChange)
        assertTrue(reaction.gain)
        assertEquals("Oh, my favourite! You remembered, dear.", world.ui.talk?.line)
        assertEquals(1, reaction.serial)
        assertEquals("1 of 10", world.ui.talk?.hearts, "20 for the talk and 80 for the gift: a whole heart")
        assertEquals(0f, world.ui.talk?.heartProgress)
    }

    @Test
    fun aLikedDishSmilesWithAHalfHeart() = runTest {
        hold(ItemIds.FRUIT_SHAKE)
        val world = besidePilar()
        world.onAction(WorldAction.Use)
        world.sendGift(GiftTab.Food, ItemIds.FRUIT_SHAKE)
        val reaction = assertNotNull(world.ui.talk?.reaction)
        assertEquals(GiftReaction.LIKED, reaction.reaction)
        assertEquals("Emote/Smile", reaction.emote)
        assertEquals("+0.5", reaction.heartsChange)
        assertEquals(villagerLines("pilar")?.liked, world.ui.talk?.line)
    }

    @Test
    fun aNeutralGiftIsFlatAndSmall() = runTest {
        hold(ItemIds.STONE)
        val world = besidePilar()
        world.onAction(WorldAction.Use)
        world.sendGift(GiftTab.Mining, ItemIds.STONE)
        val reaction = assertNotNull(world.ui.talk?.reaction)
        assertEquals(GiftReaction.NEUTRAL, reaction.reaction)
        assertEquals("Emote/Flat", reaction.emote)
        assertEquals("+0.2", reaction.heartsChange)
        assertEquals(villagerLines("pilar")?.neutral, world.ui.talk?.line)
    }

    @Test
    fun aDislikedGiftFrownsAndLosesAHeartInRed() = runTest {
        hold(ItemIds.CLAY)
        friendWith("mel", Friendship(points = 300, met = true))
        val world = atMel()
        world.onAction(WorldAction.Use)
        assertEquals("Menu", world.ui.talk?.shop, "Mel's Shop is Menu")
        world.sendGift(GiftTab.Mining, ItemIds.CLAY)
        val talk = assertNotNull(world.ui.talk)
        val reaction = assertNotNull(talk.reaction)
        assertEquals(GiftReaction.DISLIKED, reaction.reaction)
        assertEquals("Emote/Frown", reaction.emote)
        assertEquals("−1", reaction.heartsChange, "the real minus sign")
        assertFalse(reaction.gain)
        assertEquals(villagerLines("mel")?.disliked, talk.line)
        assertEquals("Menu", talk.shop, "the counter's button stays")
    }

    @Test
    fun toolsAreShownButCantBeGiven() = runTest {
        hold(ItemIds.BAIT)
        val world = besidePilar()
        world.onAction(WorldAction.Use)
        world.onAction(WorldAction.OpenGift)
        world.onAction(WorldAction.ChooseGiftTab(GiftTab.Tools))
        val picker = assertNotNull(world.ui.gift)
        val cell = picker.cells.single()
        assertEquals(ItemIds.BAIT, cell.itemId)
        assertFalse(cell.enabled, "Disabled")
        assertFalse(picker.canGive)
        assertNull(picker.selected, "nothing giftable to select")

        game.sent.clear()
        world.onAction(WorldAction.SelectGift(ItemIds.BAIT, Quality.NORMAL))
        world.onAction(WorldAction.GiveSelectedGift)
        assertTrue(game.sent.none { it is Action.GiveGift }, "a tool is never sent")
    }

    @Test
    fun aRefusalToastsTheEnginesReason() = runTest {
        hold(ItemIds.STONE)
        val world = besidePilar()
        world.onAction(WorldAction.Use)
        world.onAction(WorldAction.OpenGift)
        world.onAction(WorldAction.ChooseGiftTab(GiftTab.Mining))
        // Something else gave her a gift meanwhile: the engine refuses a second one the same day.
        friendWith("pilar", Friendship(points = 20, met = true, talkedOn = engine.date.day, giftedOn = engine.date.day))
        world.onAction(WorldAction.GiveSelectedGift)
        assertEquals("Grandma Pilar already had a gift today.", world.ui.toast?.message)
        assertEquals(ToastType.Warning, world.ui.toast?.type)
        assertNotNull(world.ui.gift, "the picker stays")
        assertEquals(2, player.inventory.count(ItemIds.STONE))
    }

    @Test
    fun theRefusalWordsAreFriendly() {
        assertEquals("Tools can't be gifts.", Rejection.CantGive(ItemIds.BAIT).message())
        assertEquals("Mel isn't here.", Rejection.NotHere("mel").message())
        assertEquals("Stone isn't in your bag.", Rejection.NotInBag(ItemIds.STONE, Quality.NORMAL).message())
    }

    @Test
    fun heartsChangeReadsAsPartsOfAHeart() {
        assertEquals("+0.8", heartsChangeText(80, 100))
        assertEquals("+1", heartsChangeText(100, 100))
        assertEquals("−1", heartsChangeText(-100, 100))
        assertEquals("+1.6", heartsChangeText(160, 100))
        assertNull(heartsChangeText(0, 100))
    }

    private companion object {
        val STORE_DOOR = Tile(4, 0)
        val EATERY_DOOR = Tile(8, 0)
    }
}
