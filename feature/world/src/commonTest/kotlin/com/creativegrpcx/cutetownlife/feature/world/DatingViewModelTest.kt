package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.data.GameRepository
import com.creativegrpcx.cutetownlife.core.designsystem.ToastType
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.DatePlace
import com.creativegrpcx.cutetownlife.core.sim.Friendship
import com.creativegrpcx.cutetownlife.core.sim.Outcome
import com.creativegrpcx.cutetownlife.core.sim.Partner
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Quality
import com.creativegrpcx.cutetownlife.core.sim.Skill
import com.creativegrpcx.cutetownlife.core.sim.braceletPrice
import com.creativegrpcx.cutetownlife.core.sim.braceletThreadPrice
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.dinnerPrice
import com.creativegrpcx.cutetownlife.core.sim.friendshipWith
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
import com.creativegrpcx.cutetownlife.core.ui.ASK_OUT_YES
import com.creativegrpcx.cutetownlife.core.ui.askOutNo
import com.creativegrpcx.cutetownlife.core.ui.pesos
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

/** Dating on screen (CTL-900, D-1302): the forge's Jewelry tab, asking out, the Date button and sheet, the scene. */
@OptIn(ExperimentalCoroutinesApi::class)
class DatingViewModelTest {
    @BeforeTest
    fun mainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun reset() = Dispatchers.resetMain()

    /** The fake repository, recording every action the screen sends the engine. */
    private class Recording(private val fake: FakeGameRepository) : GameRepository by fake {
        val sent = mutableListOf<Action>()

        override suspend fun act(action: Action): Outcome? {
            if (action !is Action.ClaimDailyGoal) sent += action
            return fake.act(action)
        }
    }

    private val fake = FakeGameRepository()
    private val game = Recording(fake)

    @BeforeTest
    fun openTheSlot() = runTest {
        fake.open(1)
        human { it.copy(cash = 5_000, stamina = 500) }
    }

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

    private fun hold(itemId: String, count: Long = 1) =
        human { it.copy(inventory = it.inventory.add(itemId, count, engine.date, Quality.NORMAL)) }

    /** Ivy met, talked to today, at [hearts] whole hearts. */
    private fun ivyAt(hearts: Int) = human {
        val friendship = Friendship(hearts * 100, met = true, talkedOn = engine.date.day)
        it.copy(friendship = it.friendship + ("ivy" to friendship))
    }

    private fun datingIvy(lastDate: com.creativegrpcx.cutetownlife.core.model.GameDate? = null) =
        human { it.copy(partner = Partner("ivy", engine.date, lastDate)) }

    private suspend fun at(clock: Clock) {
        fake.act(Action.Wait(clock.minutes - player.clock.minutes))
        game.sent.clear()
    }

    /** 08:30, the talk box open with Ivy at her post (she stands at tile (9, 2); you stand beside her). */
    private suspend fun TestScope.talkingToIvy(): WorldViewModel {
        at(Clock.at(8, 30))
        val world = world()
        world.onAction(WorldAction.Moved(Tile(8, 2)))
        world.onAction(WorldAction.Use)
        assertEquals("ivy", world.ui.talk?.villagerId, "the talk box is open with Ivy")
        game.sent.clear()
        return world
    }

    private fun WorldViewModel.giveBracelet() {
        onAction(WorldAction.OpenGift)
        onAction(WorldAction.ChooseGiftTab(GiftTab.Goods))
        onAction(WorldAction.SelectGift(ItemIds.FRIENDSHIP_BRACELET, Quality.NORMAL))
        onAction(WorldAction.GiveSelectedGift)
    }

    // The forge's Jewelry tab.

    private fun WorldViewModel.openForge() {
        onAction(WorldAction.Moved(ORE_ROW_DOOR))
        onAction(WorldAction.Moved(BY_THE_FORGE))
        assertEquals(Verb.Smelt, ui.inReach?.verb)
        onAction(WorldAction.Use)
        onAction(WorldAction.ChooseForgeTab(ForgeTab.Jewelry))
    }

    @Test
    fun theJewelryTabHasTheBraceletAndItsTwoButtons() = runTest {
        at(Clock.at(9, 0))
        val world = world()
        world.openForge()
        val sheet = assertNotNull(world.ui.smelt)
        assertEquals(ForgeTab.Jewelry, sheet.tab)
        val jewelry = assertNotNull(sheet.jewelry)
        assertEquals("Item/Friendship bracelet", jewelry.sprite)
        assertEquals("Friendship bracelet", jewelry.name)
        assertEquals("In bag 0", jewelry.inBag)
        assertEquals("Buy · ${pesos(engine.braceletPrice())}", jewelry.buy.label)
        assertEquals("Buy · ₱250", jewelry.buy.label)
        assertTrue(jewelry.buy.enabled)
        assertEquals("Make · 1 quartz + ₱60", jewelry.make.label)
        assertEquals("Mining 2", jewelry.make.why, "Mining 1: the level first")
        assertFalse(jewelry.make.enabled)
    }

    @Test
    fun theReasonsFollowTheEnginesOrder() = runTest {
        at(Clock.at(9, 0))
        val jewelry = { engine.jewelrySheet(player) }
        assertEquals("Mining 2", jewelry().make.why)
        human { it.copy(skillMilliXp = it.skillMilliXp + (Skill.MINING to 100_000L)) }
        assertEquals("No quartz", jewelry().make.why)
        hold(ItemIds.QUARTZ)
        assertNull(jewelry().make.why)
        assertTrue(jewelry().make.enabled)
        human { it.copy(cash = engine.braceletThreadPrice() - 1) }
        assertEquals("Need ${pesos(engine.braceletThreadPrice())}", jewelry().make.why)
        assertEquals("Need ₱250", jewelry().buy.why)
        assertFalse(jewelry().buy.enabled)

        human { it.copy(cash = 5_000) }
        at(Clock.at(16, 45))
        assertNull(jewelry().make.why, "16:45 + 10 min is still before 17:00")
        assertNull(jewelry().buy.why)
        at(Clock.at(16, 55))
        assertEquals("Closed", jewelry().make.why, "a bracelet takes 10 min: not after 16:50")
        assertEquals("Closed", jewelry().buy.why, "an errand takes 10 min too")
        at(Clock.at(17, 30))
        assertEquals("Closed", jewelry().buy.why)
    }

    @Test
    fun buyAndMakeSendTheEnginesActions() = runTest {
        at(Clock.at(9, 0))
        human { it.copy(skillMilliXp = it.skillMilliXp + (Skill.MINING to 100_000L)) }
        hold(ItemIds.QUARTZ)
        val world = world()
        world.openForge()
        val cash = player.cash

        world.onAction(WorldAction.BuyBracelet)
        assertEquals(Action.BuyBracelet, game.sent.last())
        assertEquals(1, player.inventory.count(ItemIds.FRIENDSHIP_BRACELET))
        assertEquals(cash - 250, player.cash)
        assertEquals("Bought a friendship bracelet", world.ui.toast?.message)
        assertEquals(ToastType.Positive, world.ui.toast?.type)
        assertEquals("In bag 1", world.ui.smelt?.jewelry?.inBag)

        world.onAction(WorldAction.MakeBracelet)
        assertEquals(Action.MakeBracelet, game.sent.last())
        assertEquals(2, player.inventory.count(ItemIds.FRIENDSHIP_BRACELET))
        assertEquals(0, player.inventory.count(ItemIds.QUARTZ))
        assertEquals("Made a friendship bracelet", world.ui.toast?.message)
        assertEquals("No quartz", world.ui.smelt?.jewelry?.make?.why)

        // A Disabled button sends nothing; it toasts why.
        game.sent.clear()
        world.onAction(WorldAction.MakeBracelet)
        assertTrue(game.sent.isEmpty())
        assertEquals("No quartz", world.ui.toast?.message)
    }

    @Test
    fun theForgeOpensOnSmeltEachTime() = runTest {
        at(Clock.at(9, 0))
        val world = world()
        world.openForge()
        assertEquals(ForgeTab.Jewelry, world.ui.smelt?.tab)
        world.onAction(WorldAction.CloseSheet)
        world.onAction(WorldAction.Use)
        assertEquals(ForgeTab.Smelt, world.ui.smelt?.tab)
    }

    // Asking out.

    @Test
    fun theAskCardComesOnlyAtEightHeartsForACandidate() = runTest {
        hold(ItemIds.FRIENDSHIP_BRACELET, 3)
        ivyAt(7)
        val world = talkingToIvy()
        world.giveBracelet()
        assertNull(world.ui.askOut, "7 hearts: no card, the gift goes as usual")
        assertTrue(game.sent.last() is Action.GiveGift)
        assertNull(player.partner)

        // 8 hearts: the card first, nothing sent.
        human { it.copy(friendship = it.friendship + ("ivy" to Friendship(800, met = true, talkedOn = 1))) }
        val again = talkingToIvyAgain()
        game.sent.clear()
        again.giveBracelet()
        val ask = assertNotNull(again.ui.askOut)
        assertEquals("Ask Ivy out?", ask.title)
        assertEquals(
            "Jewelry given at 8 hearts asks Ivy to date you. She dates one person at a time.",
            ask.body,
        )
        assertEquals("Ask her out", ask.confirm)
        assertEquals("Not now", ask.dismiss)
        assertTrue(game.sent.isEmpty(), "nothing is sent before the answer")

        // Not now keeps the picker.
        again.onAction(WorldAction.ConfirmAskOut(ask = false))
        assertNull(again.ui.askOut)
        assertNotNull(again.ui.gift)
        assertTrue(game.sent.isEmpty())
    }

    private suspend fun TestScope.talkingToIvyAgain(): WorldViewModel {
        val world = world()
        world.onAction(WorldAction.Moved(Tile(8, 2)))
        world.onAction(WorldAction.Use)
        assertEquals("ivy", world.ui.talk?.villagerId)
        return world
    }

    @Test
    fun noCardForNonCandidatesOrThePartner() = runTest {
        hold(ItemIds.FRIENDSHIP_BRACELET, 3)
        // Pilar isn't a candidate: jewelry from a friend, no card.
        human { it.copy(friendship = it.friendship + ("pilar" to Friendship(1_000, met = true, talkedOn = 1))) }
        assertFalse(engine.asksOut(player, "pilar", ItemIds.FRIENDSHIP_BRACELET))
        assertFalse(engine.asksOut(player, "teddy", ItemIds.FRIENDSHIP_BRACELET))
        // Not jewelry: a candidate at 8 hearts and an egg.
        ivyAt(8)
        assertFalse(engine.asksOut(player, "ivy", ItemIds.EGG))
        assertTrue(engine.asksOut(player, "ivy", ItemIds.FRIENDSHIP_BRACELET))
        // The partner already: a courting gift, no card.
        datingIvy()
        assertFalse(engine.asksOut(player, "ivy", ItemIds.FRIENDSHIP_BRACELET))
        val world = talkingToIvy()
        world.giveBracelet()
        assertNull(world.ui.askOut)
        assertTrue(game.sent.last() is Action.GiveGift)
    }

    @Test
    fun aYesMakesThemYourPartner() = runTest {
        hold(ItemIds.FRIENDSHIP_BRACELET)
        ivyAt(8)
        val world = talkingToIvy()
        world.giveBracelet()
        world.onAction(WorldAction.ConfirmAskOut(ask = true))
        assertNull(world.ui.askOut)
        assertEquals(Action.GiveGift("ivy", ItemIds.FRIENDSHIP_BRACELET, Quality.NORMAL), game.sent.last())
        assertEquals("ivy", player.partner?.villagerId)
        assertEquals(0, player.inventory.count(ItemIds.FRIENDSHIP_BRACELET))
        val talk = assertNotNull(world.ui.talk)
        assertEquals(ASK_OUT_YES, talk.line)
        assertTrue(talk.dating)
        assertEquals("Nurse · dating you", talk.role)
        assertEquals("Date", talk.date)
        assertNotNull(talk.reaction, "their reaction pops as a gift's")
        assertEquals("You and Ivy are dating", world.ui.toast?.message)
        assertEquals(ToastType.Positive, world.ui.toast?.type)
    }

    @Test
    fun aKindNoWhenTheyDateAnotherPlayer() = runTest {
        hold(ItemIds.FRIENDSHIP_BRACELET)
        ivyAt(8)
        val other = engine.players.first { !it.human }.id
        fake.update { s ->
            s.copy(players = s.players.map { if (it.id == other) it.copy(partner = Partner("ivy", s.date)) else it })
        }
        val world = talkingToIvy()
        world.giveBracelet()
        world.onAction(WorldAction.ConfirmAskOut(ask = true))
        assertNull(world.ui.gift, "the picker closes")
        assertEquals(askOutNo(null), world.ui.talk?.line)
        assertEquals("I'm seeing someone. Still friends?", world.ui.talk?.line)
        assertNull(world.ui.toast, "no generic refusal toast")
        assertEquals(1, player.inventory.count(ItemIds.FRIENDSHIP_BRACELET), "the bracelet stays")
        assertNull(player.partner)
        assertFalse(world.ui.talk?.dating ?: true)
    }

    @Test
    fun aKindNoWhenYouDateSomeoneElse() = runTest {
        hold(ItemIds.FRIENDSHIP_BRACELET)
        ivyAt(8)
        human { it.copy(partner = Partner("dante", engine.date)) }
        val world = talkingToIvy()
        world.giveBracelet()
        world.onAction(WorldAction.ConfirmAskOut(ask = true))
        assertEquals(askOutNo("Dante"), world.ui.talk?.line)
        assertEquals("Aren't you seeing Dante? Still friends.", world.ui.talk?.line)
        assertNull(world.ui.toast)
        assertEquals(1, player.inventory.count(ItemIds.FRIENDSHIP_BRACELET))
        assertEquals("dante", player.partner?.villagerId)
    }

    // The Date button and sheet.

    @Test
    fun theDateButtonIsOnlyForThePartner() = runTest {
        ivyAt(8)
        val world = talkingToIvy()
        assertNull(world.ui.talk?.date)
        assertFalse(world.ui.talk?.dating ?: true)
        assertEquals("Nurse", world.ui.talk?.role)
        world.onAction(WorldAction.OpenDate)
        assertNull(world.ui.dateSheet, "not your partner: nothing opens")

        datingIvy()
        assertEquals("Date", world.ui.talk?.date)
        assertTrue(world.ui.talk?.dating ?: false)
        assertEquals("Nurse · dating you", world.ui.talk?.role)
    }

    @Test
    fun theSheetNamesThePlacesAndTheWaitBefore1800() = runTest {
        ivyAt(8)
        datingIvy()
        val world = talkingToIvy()
        world.onAction(WorldAction.OpenDate)
        val sheet = assertNotNull(world.ui.dateSheet)
        assertEquals("A date with Ivy", sheet.title)
        assertEquals(
            listOf(
                "Riverside at sunset · free",
                "Dinner at the eatery · ${pesos(engine.dinnerPrice())}",
                "Stroll at the plaza · free",
            ),
            sheet.rows.map { it.label },
        )
        assertEquals("Dinner at the eatery · ₱190", sheet.rows[1].label)
        assertEquals(DatePlace.RIVERSIDE_SUNSET, sheet.selected)
        assertEquals(listOf(true, false, false), sheet.rows.map { it.selected })
        assertEquals("Ask · Riverside at sunset", sheet.button)
        assertEquals("Meet at 18:00", sheet.meet)
        assertEquals(Clock.at(18, 0), sheet.meeting)
        assertEquals(Clock.at(18, 0).minutes - player.clock.minutes, sheet.waitMinutes)
        assertNull(sheet.blocked, "08:30: the button still works, it waits")

        world.onAction(WorldAction.ChooseDatePlace(DatePlace.PLAZA_STROLL))
        assertEquals("Ask · Stroll at the plaza", world.ui.dateSheet?.button)
        world.onAction(WorldAction.CloseDate)
        assertNull(world.ui.dateSheet)
        assertNotNull(world.ui.talk)
    }

    @Test
    fun theSheetHasNoMeetLineInTheEvening() = runTest {
        ivyAt(8)
        datingIvy()
        val world = talkingToIvy()
        at(Clock.at(18, 30))
        world.onAction(WorldAction.OpenDate)
        val sheet = assertNotNull(world.ui.dateSheet)
        assertNull(sheet.meet)
        assertEquals(0, sheet.waitMinutes)
        assertNull(sheet.blocked)
    }

    @Test
    fun eachRefusalHasItsReason() = runTest {
        ivyAt(8)
        datingIvy()
        at(Clock.at(18, 30))
        fun sheet(place: DatePlace = DatePlace.RIVERSIDE_SUNSET) = assertNotNull(engine.dateSheet(player, "ivy", place))

        // Dinner: the cash first, then the hours.
        human { it.copy(cash = engine.dinnerPrice() - 1) }
        assertEquals("Not enough cash", sheet(DatePlace.EATERY_DINNER).blocked)
        assertNull(sheet(DatePlace.RIVERSIDE_SUNSET).blocked, "free dates need no cash")
        human { it.copy(cash = 5_000) }
        assertNull(sheet(DatePlace.EATERY_DINNER).blocked)

        // 20:59: still before 21:00, but the eatery can't take an errand any more.
        at(Clock((20 - 5) * 60 + 59))
        assertEquals("Eatery closed", sheet(DatePlace.EATERY_DINNER).blocked)
        assertNull(sheet(DatePlace.PLAZA_STROLL).blocked)

        // From 21:00 no date starts.
        at(Clock.at(21, 0))
        assertEquals("Too late", sheet().blocked)

        // Today's date was had: it comes first.
        datingIvy(lastDate = engine.date)
        assertEquals("Date today", sheet().blocked)
        assertEquals("Date today", sheet(DatePlace.EATERY_DINNER).blocked)
    }

    @Test
    fun theDateSheetOnlyExistsForThePartner() = runTest {
        ivyAt(8)
        assertNull(engine.dateSheet(player, "ivy", DatePlace.RIVERSIDE_SUNSET))
        datingIvy()
        assertNotNull(engine.dateSheet(player, "ivy", DatePlace.RIVERSIDE_SUNSET))
        assertNull(engine.dateSheet(player, "dante", DatePlace.RIVERSIDE_SUNSET))
    }

    // The scene and what it sends.

    @Test
    fun askWaitsThenGoesOnTheDateWhenTheSceneEnds() = runTest {
        ivyAt(8)
        datingIvy()
        val world = talkingToIvy()
        val before = player.friendshipWith("ivy").points
        world.onAction(WorldAction.OpenDate)
        world.onAction(WorldAction.AskOnDate)

        val scene = assertNotNull(world.ui.heartScene)
        assertEquals(DatePlace.RIVERSIDE_SUNSET, scene.date)
        assertEquals(SceneTint.Sunset, scene.tint, "the riverside is at sunset")
        assertEquals("The riverside, at sunset", scene.scene.setting)
        assertEquals("Ivy", scene.name)
        assertEquals(570, scene.waitMinutes)
        assertNull(world.ui.dateSheet)
        assertNull(world.ui.talk)
        assertTrue(world.ui.holdsWalking)
        assertTrue(game.sent.isEmpty(), "nothing is sent until the scene ends")
        assertEquals(Clock.at(8, 30), player.clock)

        world.onAction(WorldAction.FinishHeartScene(listOf(0, 1)))
        assertNull(world.ui.heartScene)
        assertEquals(
            listOf(Action.Wait(570), Action.GoOnDate("ivy", DatePlace.RIVERSIDE_SUNSET, listOf(0, 1))),
            game.sent.toList(),
        )
        assertEquals(Clock.at(20, 0), player.clock, "waited to 18:00, then 2 hours")
        assertEquals(engine.date, player.partner?.lastDate)
        assertTrue(player.friendshipWith("ivy").points > before)
        assertEquals("Date with Ivy: hearts up", world.ui.toast?.message)
        assertEquals(ToastType.Positive, world.ui.toast?.type)
    }

    @Test
    fun aDinnerDatePaysAndUsesTheEveningTint() = runTest {
        ivyAt(8)
        datingIvy()
        val world = talkingToIvy()
        at(Clock.at(19, 30))
        val cash = player.cash
        world.onAction(WorldAction.OpenDate)
        world.onAction(WorldAction.ChooseDatePlace(DatePlace.EATERY_DINNER))
        world.onAction(WorldAction.AskOnDate)
        val scene = assertNotNull(world.ui.heartScene)
        assertEquals(SceneTint.Dusk, scene.tint, "19:30")
        assertEquals(0, scene.waitMinutes)
        world.onAction(WorldAction.FinishHeartScene(listOf(1, 1)))
        assertEquals(listOf<Action>(Action.GoOnDate("ivy", DatePlace.EATERY_DINNER, listOf(1, 1))), game.sent.toList())
        assertEquals(cash - engine.dinnerPrice(), player.cash)
    }

    @Test
    fun aBlockedDateToastsWhyAndStartsNoScene() = runTest {
        ivyAt(8)
        datingIvy(lastDate = engine.date)
        val world = talkingToIvy()
        world.onAction(WorldAction.OpenDate)
        assertEquals("Date today", world.ui.dateSheet?.blocked)
        world.onAction(WorldAction.AskOnDate)
        assertNull(world.ui.heartScene)
        assertEquals("Date today", world.ui.toast?.message)
        assertEquals(ToastType.Warning, world.ui.toast?.type)
        assertTrue(game.sent.isEmpty())
    }

    @Test
    fun leavingTheDateSceneSendsNothing() = runTest {
        ivyAt(8)
        datingIvy()
        val world = talkingToIvy()
        world.onAction(WorldAction.OpenDate)
        world.onAction(WorldAction.AskOnDate)
        world.onAction(WorldAction.Back)
        assertEquals(true, world.ui.heartScene?.leaving)
        world.onAction(WorldAction.ConfirmLeaveScene(leave = true))
        assertNull(world.ui.heartScene)
        assertTrue(game.sent.isEmpty())
        assertNull(player.partner?.lastDate)
        assertEquals(Clock.at(8, 30), player.clock)
    }

    @Test
    fun theEnginesRefusalAfterTheSceneIsToasted() = runTest {
        ivyAt(8)
        datingIvy()
        val world = talkingToIvy()
        world.onAction(WorldAction.OpenDate)
        world.onAction(WorldAction.AskOnDate)
        // Something else used the day up while the scene played: today's date was had.
        datingIvy(lastDate = engine.date)
        world.onAction(WorldAction.FinishHeartScene(listOf(0, 0)))
        assertEquals("You've had a date today.", world.ui.toast?.message)
        assertEquals(ToastType.Warning, world.ui.toast?.type)
    }

    // The People app.

    @Test
    fun theProfileAndListShowThePartner() = runTest {
        human {
            it.copy(
                friendship = it.friendship +
                    ("pilar" to Friendship(300, met = true)) + ("ivy" to Friendship(900, met = true)),
            )
        }
        val none = engine.phonePeople(player, PeopleTab.All, "ivy")
        assertEquals(listOf("pilar", "ivy"), none.rows.map { it.villagerId }, "the roster's order without a partner")
        assertNull(none.rows.last().dating)
        assertTrue(none.open?.datingLines.orEmpty().isEmpty())

        val since = engine.date
        datingIvy()
        val dating = engine.phonePeople(player, PeopleTab.All, "ivy")
        assertEquals(listOf("ivy", "pilar"), dating.rows.map { it.villagerId }, "the partner first")
        assertEquals("Dating you", dating.rows.first().dating)
        assertNull(dating.rows.last().dating)
        assertEquals(listOf("Dating you · since Dry 1", "No date yet"), dating.open?.datingLines)
        assertEquals(1, since.day)

        human {
            it.copy(partner = Partner("ivy", since, lastDate = com.creativegrpcx.cutetownlife.core.model.GameDate(9)))
        }
        assertEquals(
            listOf("Dating you · since Dry 1", "Last date: Dry 9"),
            engine.phonePeople(player, PeopleTab.All, "ivy").open?.datingLines,
        )
        assertTrue(engine.phonePeople(player, PeopleTab.All, "pilar").open?.datingLines.orEmpty().isEmpty())
    }

    @Test
    fun thePhoneOpensThePartnersProfile() = runTest {
        human { it.copy(friendship = it.friendship + ("ivy" to Friendship(900, met = true))) }
        datingIvy()
        val world = world()
        world.onAction(WorldAction.OpenPhone)
        world.onAction(WorldAction.OpenPhoneApp(PhoneApp.People))
        world.onAction(WorldAction.OpenPerson("ivy"))
        val open = (world.ui.phone as PhoneSheet.PeopleApp).people.open
        assertEquals(2, open?.datingLines?.size)
        assertEquals("Dating you", open?.row?.dating)
    }

    private companion object {
        val ORE_ROW_DOOR = Tile(11, 0)
        val BY_THE_FORGE = Tile(1, 1)
    }
}
