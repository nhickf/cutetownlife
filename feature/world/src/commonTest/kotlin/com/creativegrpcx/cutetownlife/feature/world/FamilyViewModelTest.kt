package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.data.GameRepository
import com.creativegrpcx.cutetownlife.core.designsystem.ToastType
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.FurnitureKind
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Pronoun
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.render.CharacterLook
import com.creativegrpcx.cutetownlife.core.render.CollisionGrid
import com.creativegrpcx.cutetownlife.core.render.PreparedLook
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.render.prepare
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Child
import com.creativegrpcx.cutetownlife.core.sim.Expecting
import com.creativegrpcx.cutetownlife.core.sim.Family
import com.creativegrpcx.cutetownlife.core.sim.FamilyKind as Birth
import com.creativegrpcx.cutetownlife.core.sim.FamilyStage
import com.creativegrpcx.cutetownlife.core.sim.Friendship
import com.creativegrpcx.cutetownlife.core.sim.GiftReaction
import com.creativegrpcx.cutetownlife.core.sim.Notice
import com.creativegrpcx.cutetownlife.core.sim.NoticeFrom
import com.creativegrpcx.cutetownlife.core.sim.NoticeKind
import com.creativegrpcx.cutetownlife.core.sim.Outcome
import com.creativegrpcx.cutetownlife.core.sim.Pet
import com.creativegrpcx.cutetownlife.core.sim.PetKind
import com.creativegrpcx.cutetownlife.core.sim.Placement
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Quality
import com.creativegrpcx.cutetownlife.core.sim.RingTier
import com.creativegrpcx.cutetownlife.core.sim.Spouse
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
import com.creativegrpcx.cutetownlife.core.ui.GreetingWeather
import com.creativegrpcx.cutetownlife.core.ui.arrivalCard
import com.creativegrpcx.cutetownlife.core.ui.childGiftLine
import com.creativegrpcx.cutetownlife.core.ui.childGreeting
import com.creativegrpcx.cutetownlife.core.ui.dayLabel
import com.creativegrpcx.cutetownlife.core.ui.needsBedNotice
import com.creativegrpcx.cutetownlife.core.ui.stageUpLine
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

/**
 * Children on screen (CTL-917, D-1304): the Family button and the start-family card with its refusals, the expecting
 * line and the Calendar's mark, the arrival card and its rename, the baby in its crib and the child at home, the talk
 * box and gifts, the People app's Family rows and profile, the morning lines and the bed notice in Messages.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class FamilyViewModelTest {
    @BeforeTest
    fun mainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun reset() = Dispatchers.resetMain()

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

    private fun married(movedIn: Boolean = true) = human {
        it.copy(spouse = Spouse("ivy", engine.date, RingTier.SIMPLE, movedIn = movedIn), strayAnswered = true)
    }

    /** Day 40, so a child can have been born before today. */
    private fun midGame() = fake.update { it.copy(date = GameDate(40)) }

    private fun kid(
        number: Int = 1,
        name: String = "Mara",
        ageAtArrival: Int = 1,
        adopted: Boolean = true,
        birthday: Int = 35,
        pronoun: Pronoun = Pronoun.SHE,
    ) = Child("child-$number", name, pronoun, GameDate(birthday), adopted, ageAtArrival)

    private fun children(vararg kids: Child) = human { it.copy(family = Family(kids.toList(), it.family.expecting)) }

    private fun place(vararg pieces: Placement) = human {
        it.copy(furniture = it.furniture.copy(placed = it.furniture.placed + pieces))
    }

    private fun hold(itemId: String, count: Long = 2) =
        human { it.copy(inventory = it.inventory.add(itemId, count, engine.date, Quality.NORMAL)) }

    private suspend fun at(clock: Clock) {
        fake.act(Action.Wait(clock.minutes - player.clock.minutes))
        game.sent.clear()
    }

    /** At home with the world open, at [clock] (16:00: day 40 is a school day, and the children are home by then). */
    private suspend fun TestScope.home(clock: Clock = Clock.at(16, 0)): WorldViewModel {
        at(clock)
        val world = world()
        world.onAction(WorldAction.Moved(HOUSE_DOOR))
        assertEquals("house-1", world.ui.map?.id)
        return world
    }

    /** Beside your bed, the tile you wake on. */
    private fun WorldViewModel.atBed() = onAction(WorldAction.Moved(BED_SIDE))

    // The Family button and the start-family card.

    @Test
    fun theFamilyButtonShowsOnlyAtYourBedWithAMovedInSpouse() = runTest {
        married(movedIn = false)
        val world = home()
        world.atBed()
        assertEquals(Verb.Sleep, world.ui.inReach?.verb)
        assertFalse(world.ui.familyButton, "the spouse hasn't moved in")

        married()
        assertTrue(world.ui.familyButton)

        world.onAction(WorldAction.Moved(Tile(3, 5)))
        assertEquals(Verb.Enter, world.ui.inReach?.verb)
        assertFalse(world.ui.familyButton, "not away from the bed")

        human { it.copy(spouse = null) }
        world.atBed()
        assertFalse(world.ui.familyButton, "nobody married")
    }

    @Test
    fun noFamilyButtonInTheVillageNotEvenAtTheHouseDoorThatSleeps() = runTest {
        married()
        at(Clock.at(19, 0))
        val world = world()
        assertFalse(world.ui.familyButton)
        world.onAction(WorldAction.Moved(Tile(7, 2)))
        assertEquals(Verb.Sleep, world.ui.inReach?.verb, "the house door sleeps in the evening")
        assertNull(world.ui.inReach?.interactable)
        assertFalse(world.ui.familyButton, "but it isn't the bed")
    }

    @Test
    fun theButtonOpensTheCardFromCoreUisWords() = runTest {
        married()
        val world = home()
        world.atBed()
        world.onAction(WorldAction.OpenFamily)

        val card = assertNotNull(world.ui.startFamily)
        assertEquals("Start a family with Ivy?", card.title)
        assertEquals(
            listOf(
                "A baby arrives in 14 days.",
                "Or adopt through the Village Hall: a child comes home in 7.",
            ),
            card.lines,
        )
        assertEquals("Not now", card.notNow)
        assertEquals("Have a baby", card.haveBaby)
        assertEquals("Adopt · ₱500", card.adopt)
        assertNull(card.babyBlocked)
        assertNull(card.adoptBlocked)
        assertNull(card.expecting)
        assertTrue(world.ui.holdsWalking, "the card holds walking")
        assertFalse(world.ui.familyButton, "the button hides under the card")

        world.onAction(WorldAction.CloseFamily)
        assertNull(world.ui.startFamily)
        assertTrue(game.sent.none { it is Action.StartFamily })
        world.onAction(WorldAction.OpenFamily)
        world.onAction(WorldAction.Back)
        assertNull(world.ui.startFamily, "Back closes it")
        assertNull(world.ui.pause, "and nothing else")
    }

    @Test
    fun eachRefusalDisablesTheRightButtonWithTheEnginesWords() = runTest {
        married()
        human { it.copy(cash = 100) }
        children(kid(1))
        val card = assertNotNull(engine.startFamilyUi(player))
        assertEquals("Needs a bigger house", card.babyBlocked)
        assertEquals("Needs a bigger house", card.adoptBlocked)

        human { it.copy(houseUpgrade1 = true) }
        val cash = assertNotNull(engine.startFamilyUi(player))
        assertNull(cash.babyBlocked, "a baby costs nothing")
        assertEquals("Not enough cash", cash.adoptBlocked)

        human { it.copy(houseUpgrade1 = true, houseUpgrade2 = true) }
        children(kid(1), kid(2, "Tala"), kid(3, "Nico", pronoun = Pronoun.HE))
        val full = assertNotNull(engine.startFamilyUi(player))
        assertEquals("Family is full", full.babyBlocked)
        assertEquals("Family is full", full.adoptBlocked)

        human { it.copy(spouse = it.spouse?.copy(movedIn = false)) }
        children()
        val moving = assertNotNull(engine.startFamilyUi(player))
        assertEquals("Moves in tonight", moving.babyBlocked)
        assertEquals("Moves in tonight", moving.adoptBlocked)
    }

    @Test
    fun aBlockedButtonSendsNothingAndToastsWhy() = runTest {
        married()
        human { it.copy(cash = 100) }
        val world = home()
        world.atBed()
        world.onAction(WorldAction.OpenFamily)
        assertEquals("Not enough cash", world.ui.startFamily?.adoptBlocked)
        game.sent.clear()
        world.onAction(WorldAction.Adopt)

        assertTrue(game.sent.isEmpty())
        assertEquals("Not enough cash", world.ui.toast?.message)
        assertEquals(ToastType.Warning, world.ui.toast?.type)
        assertNotNull(world.ui.startFamily, "the card stays")
    }

    @Test
    fun haveABabySendsStartFamilyAndToasts() = runTest {
        married()
        val world = home()
        world.atBed()
        world.onAction(WorldAction.OpenFamily)
        world.onAction(WorldAction.HaveBaby)

        assertEquals(listOf<Action>(Action.StartFamily(Birth.BABY)), game.sent.toList())
        assertEquals(Expecting(Birth.BABY, engine.date.day + 14), player.family.expecting)
        assertNull(world.ui.startFamily, "the card closes")
        assertEquals("Your baby arrives in 14 days.", world.ui.toast?.message)
        assertEquals(ToastType.Positive, world.ui.toast?.type)
    }

    @Test
    fun adoptSendsStartFamilyAndPaysTheFee() = runTest {
        married()
        human { it.copy(cash = 2_000) }
        val world = home()
        world.atBed()
        world.onAction(WorldAction.OpenFamily)
        world.onAction(WorldAction.Adopt)

        assertEquals(listOf<Action>(Action.StartFamily(Birth.ADOPT)), game.sent.toList())
        assertEquals(Expecting(Birth.ADOPT, engine.date.day + 7), player.family.expecting)
        assertTrue(player.cash < 2_000, "the Village Hall's fee")
        assertEquals("Your child comes home in 7 days.", world.ui.toast?.message)
    }

    @Test
    fun whileExpectingTheCardSaysSoWithoutAName() = runTest {
        married()
        human { it.copy(family = Family(expecting = Expecting(Birth.BABY, engine.date.day + 5))) }
        val world = home()
        world.atBed()
        world.onAction(WorldAction.OpenFamily)
        val card = assertNotNull(world.ui.startFamily)

        assertEquals("Your baby arrives in 5 days.", card.expecting)
        assertEquals("Close", card.close)
        assertEquals(listOf("Your baby arrives in 5 days."), card.lines)

        human { it.copy(family = Family(expecting = Expecting(Birth.ADOPT, engine.date.day + 5))) }
        assertEquals("Your child comes home in 5 days.", world.ui.startFamily?.expecting)
        human { it.copy(family = Family(expecting = Expecting(Birth.ADOPT, engine.date.day + 1))) }
        assertEquals("Your child comes home tomorrow.", world.ui.startFamily?.expecting)
        world.onAction(WorldAction.CloseFamily)
        assertNull(world.ui.startFamily)
    }

    @Test
    fun theCalendarMarksTheArrivalDayWhileExpecting() = runTest {
        married()
        val arrives = engine.date.day + 9
        human { it.copy(family = Family(expecting = Expecting(Birth.BABY, arrives))) }
        val calendar = engine.phoneCalendar(player, 0, arrives)

        assertEquals("Icon/Heart", CalendarMark.Arrival.sprite)
        val cell = calendar.days.single { it.day == arrives }
        assertTrue(CalendarMark.Arrival in cell.marks)
        assertTrue(CalendarMark.Arrival in calendar.legend)
        assertEquals(
            listOf(CalendarEntryUi(CalendarEntryKind.Arrival, "Your baby arrives")),
            calendar.detail?.entries?.filter { it.kind == CalendarEntryKind.Arrival },
        )
        human { it.copy(family = Family(expecting = Expecting(Birth.ADOPT, arrives))) }
        assertEquals(
            "Your child comes home",
            engine.calendarEntries(player, GameDate(arrives)).single { it.kind == CalendarEntryKind.Arrival }.title,
        )

        human { it.copy(family = Family()) }
        val none = engine.phoneCalendar(player, 0, arrives)
        assertTrue(none.days.none { CalendarMark.Arrival in it.marks })
        assertFalse(CalendarMark.Arrival in none.legend, "the legend only while expecting")
    }

    // The arrival.

    /** A baby due tomorrow; sleeps; the night and the morning card are put away. */
    private suspend fun TestScope.arrivalMorning(kind: Birth = Birth.BABY): WorldViewModel {
        married()
        human { it.copy(family = Family(expecting = Expecting(kind, engine.date.day + 1))) }
        val world = world()
        game.act(Action.Sleep)
        return world
    }

    @Test
    fun theMorningCardsFirstLineIsTheHeadlineThenTheCardFollows() = runTest {
        val world = arrivalMorning()
        val child = player.family.children.single()
        val headline = arrivalCard(child, adopted = false, cribBoxed = false).headline

        assertEquals(headline, world.ui.morning?.today?.first())
        assertNull(world.ui.childArrival, "the card waits for the night and morning cards")
        world.onAction(WorldAction.DismissNight)
        assertNull(world.ui.childArrival)
        world.onAction(WorldAction.DismissMorning)

        val card = assertNotNull(world.ui.childArrival)
        assertEquals(headline, card.headline)
        assertEquals(child.id, card.childId)
        assertEquals(child.name, card.name, "prefilled with the child's own")
        assertEquals("Welcome, ${child.name}", card.welcome)
        assertEquals("Rename", card.renameButton)
        assertEquals("A crib was added to the house.", card.crib)
        assertTrue(card.rename.startsWith("You can rename "))
        assertTrue(world.ui.holdsWalking)
        world.onAction(WorldAction.Back)
        assertNotNull(world.ui.childArrival, "only its buttons answer it")
    }

    @Test
    fun anAdoptedChildHasNoCribLine() = runTest {
        val world = arrivalMorning(Birth.ADOPT)
        world.onAction(WorldAction.DismissNight)
        world.onAction(WorldAction.DismissMorning)
        val card = assertNotNull(world.ui.childArrival)
        assertNull(card.crib)
        assertTrue(card.headline.endsWith("is home. Welcome to the family!"))
    }

    @Test
    fun renameSendsTheNameAndToasts() = runTest {
        val world = arrivalMorning()
        world.onAction(WorldAction.DismissNight)
        world.onAction(WorldAction.DismissMorning)
        world.onAction(WorldAction.SetChildName("Mara"))
        assertEquals("Mara", world.ui.childArrival?.name)
        game.sent.clear()
        world.onAction(WorldAction.RenameChild)

        assertEquals(listOf<Action>(Action.RenameChild("child-1", "Mara")), game.sent.toList())
        assertEquals("Mara", player.family.children.single().name)
        assertEquals("Renamed to Mara.", world.ui.toast?.message)
        assertEquals(ToastType.Positive, world.ui.toast?.type)
        assertEquals("Welcome, Mara", world.ui.childArrival?.welcome, "the card stays, with the new name")
    }

    @Test
    fun aRefusedNameShowsUnderTheFieldAndTypingClearsIt() = runTest {
        val world = arrivalMorning()
        world.onAction(WorldAction.DismissNight)
        world.onAction(WorldAction.DismissMorning)
        val before = player.family.children.single().name
        world.onAction(WorldAction.SetChildName("R2D2!"))
        world.onAction(WorldAction.RenameChild)

        assertEquals(before, player.family.children.single().name)
        assertEquals("Letters and spaces only.", world.ui.childArrival?.error)
        world.onAction(WorldAction.SetChildName("Mara"))
        assertNull(world.ui.childArrival?.error)
        world.onAction(WorldAction.SetChildName("   "))
        world.onAction(WorldAction.RenameChild)
        assertEquals("Type a name.", world.ui.childArrival?.error)
    }

    @Test
    fun welcomePutsTheCardAwayForGood() = runTest {
        val world = arrivalMorning()
        world.onAction(WorldAction.DismissNight)
        world.onAction(WorldAction.DismissMorning)
        game.sent.clear()
        world.onAction(WorldAction.WelcomeChild)

        assertNull(world.ui.childArrival)
        assertTrue(game.sent.isEmpty(), "nothing is sent")
        assertFalse(world.ui.holdsWalking)
        world.onAction(WorldAction.Moved(Tile(2, 2)))
        assertNull(world.ui.childArrival, "not again today")
    }

    // The baby and the child at home.

    @Test
    fun aBabyIsInItsCribAndTheCribTilesReachIt() = runTest {
        married()
        midGame()
        place(Placement(FurnitureKind.CRIB, 1, 4))
        children(kid(1, ageAtArrival = 0, adopted = false))
        val world = home()
        val baby = world.ui.homeChildren.single()
        val map = assertNotNull(world.ui.map)

        assertEquals(FamilyStage.BABY, baby.stage)
        assertNull(baby.look, "the crib's sprite holds the baby")
        assertEquals(listOf(Tile(1, 4), Tile(2, 4)), baby.tiles)
        assertTrue(childActors(world.ui.homeChildren, looks(world.ui.homeChildren)).isEmpty())
        assertEquals(CHILD_KIND, map.childThings(world.ui.homeChildren).single().kind)
        assertEquals("child-1", map.childThings(world.ui.homeChildren).single().childId)

        world.onAction(WorldAction.Moved(Tile(2, 5)))
        assertEquals(Verb.Talk, world.ui.inReach?.verb, "beside the crib")
        world.onAction(WorldAction.Use)
        assertEquals("child-1", world.ui.talk?.villagerId)
    }

    @Test
    fun noCribPlacedNoBabyShown() = runTest {
        married()
        midGame()
        children(kid(1, ageAtArrival = 0, adopted = false))
        assertTrue(home().ui.homeChildren.isEmpty(), "the crib is in the box")
    }

    @Test
    fun childAndTeenStandBesideTheirBedsAndBesideYoursWithout() = runTest {
        married()
        midGame()
        place(Placement(FurnitureKind.CHILD_BED, 1, 3))
        children(kid(1, "Mara", ageAtArrival = 1), kid(2, "Tala", ageAtArrival = 2))
        val world = home()
        val map = assertNotNull(world.ui.map)
        val (child, teen) = world.ui.homeChildren

        assertEquals(FamilyStage.CHILD, child.stage)
        assertEquals(CHILD_GIRL_LOOK, child.look)
        assertEquals(Tile(1, 5), child.tile, "in front of their own bed")
        assertEquals(FamilyStage.TEEN, teen.stage)
        assertEquals(TEEN_BOY_LOOK, teen.look, "child 2 wears the other look")
        assertEquals(Tile(7, 3), teen.tile, "no second bed: beside yours, not where you wake")
        assertTrue(teen.tile != BED_SIDE && teen.tile != child.tile)
        val grid = CollisionGrid.of(map)
        assertTrue(world.ui.homeChildren.all { grid.isWalkable(it.tile) }, "never in the collision grid")
        // CTL-977c: each child is their look's layers (body first), feet at the tile's bottom centre, as neighbours are.
        val actors = childActors(world.ui.homeChildren, looks(world.ui.homeChildren))
        assertEquals(listOf("Mara", "Tala"), actors.map { it.name }.distinct())
        assertEquals("char/body/4/walk-down", actors.first().sprite)
        assertTrue(actors.none { it.sprite.startsWith("Family/") })
    }

    @Test
    fun theFirstChildAndTheThirdWearThePlainPalette() {
        // CTL-977c: the atlas looks (characters-v1.json): the girl's for odd numbers, the boy's for even ones.
        assertEquals(CHILD_GIRL_LOOK, kid(1).figure(FamilyStage.CHILD))
        assertEquals(CHILD_BOY_LOOK, kid(2).figure(FamilyStage.CHILD))
        assertEquals(CHILD_GIRL_LOOK, kid(3).figure(FamilyStage.CHILD))
        assertEquals(TEEN_GIRL_LOOK, kid(3).figure(FamilyStage.TEEN))
        assertEquals(TEEN_BOY_LOOK, kid(2).figure(FamilyStage.YOUNG_ADULT))
        assertEquals(TEEN_GIRL_LOOK, kid(1).figure(FamilyStage.YOUNG_ADULT))
        assertNull(kid(1).figure(FamilyStage.BABY))
    }

    @Test
    fun theChildAvoidsThePetsTile() = runTest {
        married()
        midGame()
        human { it.copy(pet = Pet(PetKind.CAT, "Mochi", lastCaredOn = 40), strayAnswered = true) }
        children(kid(1))
        val world = home()
        val pet = assertNotNull(world.ui.homePet)
        assertTrue(world.ui.homeChildren.single().tile != pet.tile)
    }

    @Test
    fun noChildrenInTheVillage() = runTest {
        married()
        midGame()
        children(kid(1))
        assertTrue(world().ui.homeChildren.isEmpty())
    }

    // Talk and gifts.

    private suspend fun TestScope.talkingToTheChild(kid: Child = kid(1), bed: Boolean = true): WorldViewModel {
        married()
        midGame()
        if (bed) place(Placement(FurnitureKind.CHILD_BED, 1, 3))
        children(kid)
        // CTL-918: day 40 is a Friday, a school day; at 16:00 the child is home from school.
        val world = home(Clock.at(16, 0))
        val tile = world.ui.homeChildren.single().tile
        world.onAction(WorldAction.Moved(Tile(tile.x + 1, tile.y)))
        assertEquals(Verb.Talk, world.ui.inReach?.verb)
        game.sent.clear()
        world.onAction(WorldAction.Use)
        return world
    }

    @Test
    fun theTalkBoxIsTheChildsWithAFigureAndTheirGreeting() = runTest {
        val world = talkingToTheChild()
        val talk = assertNotNull(world.ui.talk)
        val child = player.family.children.single()

        assertEquals(listOf<Action>(Action.Talk("child-1")), game.sent.toList())
        assertEquals("Mara", talk.name)
        assertEquals("Child", talk.role)
        assertEquals(CHILD_GIRL_LOOK, talk.figure)
        assertEquals("0 of 10", talk.hearts, "20 points of 100")
        assertEquals(20, player.friendship.getValue("child-1").points)
        assertEquals(childGreeting(child, FamilyStage.CHILD, GreetingWeather.CLEAR), talk.line)
        assertTrue(talk.gift)
        assertNull(talk.shop)
        assertNull(talk.date)
        assertNull(talk.chore)
        assertTrue(world.ui.holdsWalking)
    }

    @Test
    fun aTapBesideTheChildTalksToo() = runTest {
        married()
        midGame()
        place(Placement(FurnitureKind.CHILD_BED, 1, 3))
        children(kid(1))
        val world = home()
        val tile = world.ui.homeChildren.single().tile
        world.onAction(WorldAction.Moved(Tile(tile.x + 1, tile.y)))
        world.onAction(WorldAction.UseAt(tile))
        assertEquals("child-1", world.ui.talk?.villagerId)
    }

    @Test
    fun aGiftGoesToTheChildAndTheirLineAnswersIt() = runTest {
        hold(ItemIds.TILAPIA, 2)
        val world = talkingToTheChild()
        world.onAction(WorldAction.OpenGift)
        assertEquals("A gift for Mara", world.ui.gift?.title)
        world.onAction(WorldAction.SelectGift(ItemIds.TILAPIA, Quality.NORMAL))
        game.sent.clear()
        world.onAction(WorldAction.GiveSelectedGift)

        assertEquals(listOf<Action>(Action.GiveGift("child-1", ItemIds.TILAPIA, Quality.NORMAL)), game.sent.toList())
        assertNull(world.ui.gift)
        val talk = assertNotNull(world.ui.talk)
        val reaction = assertNotNull(talk.reaction)
        val child = player.family.children.single()
        assertEquals(childGiftLine(child, FamilyStage.CHILD, reaction.reaction), talk.line)
        assertFalse(talk.gift, "one gift a day")
        assertTrue(player.friendship.getValue("child-1").giftedOn == engine.date.day)
    }

    @Test
    fun aBabyTakesNoGift() = runTest {
        hold(ItemIds.TILAPIA, 1)
        married()
        midGame()
        place(Placement(FurnitureKind.CRIB, 1, 4))
        children(kid(1, ageAtArrival = 0, adopted = false))
        val world = home()
        world.onAction(WorldAction.Moved(Tile(2, 5)))
        world.onAction(WorldAction.Use)
        val talk = assertNotNull(world.ui.talk)

        assertEquals("Baby", talk.role)
        assertFalse(talk.gift, "no Gift button for a baby")
        assertEquals("Furniture/Crib (baby)", talk.figure)
        assertTrue(talk.line.startsWith("("), "a baby's line is what they do, in brackets")
    }

    // The People app.

    @Test
    fun theFamilyGroupListsChildrenAfterTheSpouseAndBeforeThePet() = runTest {
        married()
        midGame()
        human {
            it.copy(
                pet = Pet(PetKind.DOG, "Bantay", caredOn = 40, lastCaredOn = 40),
                friendship = it.friendship + ("ivy" to Friendship(1_000, met = true)) +
                    ("child-1" to Friendship(250, met = true)),
            )
        }
        children(
            kid(1, "Mara", ageAtArrival = 1),
            kid(2, "Nico", ageAtArrival = 0, adopted = false, pronoun = Pronoun.HE),
        )
        val people = engine.phonePeople(player, PeopleTab.All, null)

        assertEquals(
            listOf(FamilyKind.Spouse, FamilyKind.Child, FamilyKind.Child, FamilyKind.Pet),
            people.family.map { it.kind },
        )
        val mara = people.family[1]
        assertEquals("Mara", mara.title)
        assertEquals("Adopted · Child", mara.line)
        assertEquals("2 of 10", mara.status)
        assertEquals("child-1", mara.childId)
        assertEquals(CHILD_GIRL_LOOK, mara.sprite)
        val nico = people.family[2]
        assertEquals("Baby · born ${GameDate(35).dayLabel}", nico.line)
        assertEquals("Furniture/Crib (baby)", nico.sprite)
    }

    @Test
    fun aChildsProfileShowsTheStageHeartsAndWhenTheyGrowUp() = runTest {
        married()
        midGame()
        human { it.copy(friendship = it.friendship + ("child-1" to Friendship(250, met = true))) }
        children(kid(1, "Mara", ageAtArrival = 1))
        val world = world()
        world.onAction(WorldAction.OpenPhone)
        world.onAction(WorldAction.OpenPhoneApp(PhoneApp.People))
        world.onAction(WorldAction.OpenPerson("child-1"))

        val people = (world.ui.phone as PhoneSheet.PeopleApp).people
        val profile = assertNotNull(people.child)
        assertEquals("Mara", profile.name)
        assertEquals("Child", profile.stage)
        assertEquals("Came home ${GameDate(35).withYear()}", profile.birthday)
        assertEquals("2 of 10", profile.hearts)
        assertEquals("Grows up on ${GameDate(35 + 112).withYear()}", profile.growsUp)
        assertTrue(people.isOpen)

        world.onAction(WorldAction.Back)
        val back = (world.ui.phone as PhoneSheet.PeopleApp).people
        assertNull(back.child, "Back returns to the list")
        assertTrue(back.family.any { it.kind == FamilyKind.Child })
    }

    @Test
    fun aYoungAdultNeverGrowsUpAgainAndABabyGrowsUpOnItsFirstBirthday() {
        val adult = kid(1, ageAtArrival = 3)
        assertNull(adult.growsUpOn(GameDate(40)))
        val baby = kid(2, ageAtArrival = 0, adopted = false, birthday = 30)
        assertEquals(GameDate(30 + 112), baby.growsUpOn(GameDate(40)))
        val teen = kid(3, ageAtArrival = 1, birthday = 10)
        assertEquals(GameDate(10 + 112 * 2), teen.growsUpOn(GameDate(10 + 112)), "a year at home, 2 to go")
    }

    // The morning.

    @Test
    fun theMorningNamesAStageChangeButNotOnTheArrivalDay() {
        val grown = kid(1, "Mara", ageAtArrival = 1, birthday = 10)
        val today = GameDate(10 + 112)
        val teen = grown.copy()
        val card = MorningCard("Dry 5", WeatherIcon.Clear, "Clear", listOf("Payday"))
            .withFamily(player.copy(family = Family(listOf(teen))), today)

        assertEquals(listOf(stageUpLine(teen, FamilyStage.TEEN), "Payday"), card.today)
        assertEquals("Mara is a teen now.", card.today.first())

        val quiet = MorningCard("Dry 5", WeatherIcon.Clear, "Clear", listOf("Payday"))
            .withFamily(player.copy(family = Family(listOf(teen))), GameDate(today.day + 1))
        assertEquals(listOf("Payday"), quiet.today)

        val arrived = kid(2, "Luz", ageAtArrival = 0, adopted = false, birthday = today.day)
        val both = MorningCard("Dry 5", WeatherIcon.Clear, "Clear", listOf("Payday", "a", "b"))
            .withFamily(player.copy(family = Family(listOf(teen, arrived))), today)
        assertEquals(MORNING_LINES, both.today.size, "capped")
        assertEquals(arrivalCard(arrived, adopted = false).headline, both.today.first(), "the arrival first")
        assertEquals("Mara is a teen now.", both.today[1])
    }

    // The bed notice.

    @Test
    fun theNeedsBedNoticeReachesMessagesAsAnyNotice() = runTest {
        fake.update { state ->
            state.copy(
                date = GameDate(40),
                players = state.players.map {
                    if (it.human) {
                        it.copy(
                            inbox = listOf(
                                Notice(40, NoticeFrom.VILLAGE_HALL, NoticeKind.NEEDS_BED, listOf("child-1", "Mara")),
                            ),
                        )
                    } else {
                        it
                    }
                },
            )
        }
        val world = world()
        world.onAction(WorldAction.OpenPhone)
        world.onAction(WorldAction.OpenPhoneApp(PhoneApp.Messages))

        val thread = (world.ui.phone as PhoneSheet.MessagesApp).messages.threads.single()
        assertEquals(NoticeFrom.VILLAGE_HALL, thread.from)
        assertEquals(needsBedNotice("Mara"), thread.lastLine)
    }

    private companion object {
        val HOUSE_DOOR = Tile(6, 2)
        val BED_SIDE = Tile(4, 3)
    }

    /** The children's looks as an atlas-less screen prepares them (the layers draw by name). */
    private fun looks(children: List<HomeChildUi>): Map<String, PreparedLook> {
        val atlas = Atlas(
            image = null,
            sprites = emptyMap(),
            looks = mapOf(
                CHILD_GIRL_LOOK to listOf("body/4", "hair/bob-0"),
                CHILD_BOY_LOOK to listOf("body/4", "hair/buzzcut-0"),
                TEEN_GIRL_LOOK to listOf("body/4", "hair/ponytail-0"),
                TEEN_BOY_LOOK to listOf("body/4", "hair/emo-0"),
            ),
        )
        return childLookNames(children).associateWith { atlas.prepare(CharacterLook.named(atlas, it)!!) }
    }
}
