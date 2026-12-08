package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.data.GameRepository
import com.creativegrpcx.cutetownlife.core.designsystem.ToastType
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.FurnitureKind
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.render.CollisionGrid
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Chore
import com.creativegrpcx.cutetownlife.core.sim.ChoreResult
import com.creativegrpcx.cutetownlife.core.sim.Friendship
import com.creativegrpcx.cutetownlife.core.sim.MorningSummary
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

/**
 * The pet on screen (CTL-908, D-1304): the pet at home and the Pet verb, the care sheet, the cooperative's treats, the
 * stray's card, the morning lines, Pilar's Take home and the People app's Family group, on the real engine.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class PetViewModelTest {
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

    private fun withPet(kind: PetKind = PetKind.CAT, name: String = kind.defaultName, atPilar: Boolean = false) =
        human {
            it.copy(pet = Pet(kind, name, lastCaredOn = engine.date.day, atPilar = atPilar), strayAnswered = true)
        }

    private fun hold(itemId: String, count: Long = 2, quality: Quality = Quality.NORMAL) =
        human { it.copy(inventory = it.inventory.add(itemId, count, engine.date, quality)) }

    /** The pet bed placed at (3, 3), beside the starter bed and chest: its front tile is (3, 4). */
    private fun petBedPlaced() = human {
        it.copy(
            furniture = it.furniture.copy(placed = it.furniture.placed + Placement(FurnitureKind.PET_BED, 3, 3)),
        )
    }

    private suspend fun at(clock: Clock) {
        fake.act(Action.Wait(clock.minutes - player.clock.minutes))
        game.sent.clear()
    }

    /** At home with the world open, 08:00. */
    private suspend fun TestScope.home(): WorldViewModel {
        at(Clock.at(8, 0))
        val world = world()
        world.onAction(WorldAction.Moved(HOUSE_DOOR))
        assertEquals("house-1", world.ui.map?.id)
        return world
    }

    // The pet at home.

    @Test
    fun thePetStandsInFrontOfItsPlacedBedAndNeverBlocksWalking() = runTest {
        withPet(PetKind.CAT, "Mochi")
        petBedPlaced()
        val world = home()
        val pet = assertNotNull(world.ui.homePet)

        assertEquals(Tile(3, 4), pet.tile, "the row below the pet bed")
        assertEquals("Pet/Cat", pet.sprite)
        assertEquals("Mochi", pet.name)
        assertFalse(pet.caredToday)
        val map = assertNotNull(world.ui.map)
        assertTrue(CollisionGrid.of(map).isWalkable(pet.tile), "it is not in the collision grid")
        assertEquals(listOf("Pet/Cat"), map.petActor(pet).map { it.sprite })
        assertEquals(PET, map.petThings(pet).single().kind)
        assertTrue(map.interactables.any { it.kind == PET }, "the placed pet bed reaches the pet too")
    }

    @Test
    fun aDogIsDrawnAsADog() = runTest {
        withPet(PetKind.DOG, "Bantay")
        petBedPlaced()
        assertEquals("Pet/Dog", home().ui.homePet?.sprite)
    }

    @Test
    fun withTheBedInTheBoxThePetStandsBesideYourBed() = runTest {
        withPet()
        val world = home()
        val pet = assertNotNull(world.ui.homePet)
        val map = assertNotNull(world.ui.map)

        assertTrue(CollisionGrid.of(map).isWalkable(pet.tile))
        assertTrue(pet.tile != Tile(4, 3), "not on the tile you wake on")
        assertEquals(Tile(7, 3), pet.tile, "the free tile on the bed's other side")
    }

    @Test
    fun noPetInTheVillageNorWithPilarNorWithoutOne() = runTest {
        withPet()
        val world = world()
        assertNull(world.ui.homePet, "the village")
        assertNull(world.ui.map?.petThings(world.ui.homePet)?.firstOrNull())

        world.onAction(WorldAction.Moved(HOUSE_DOOR))
        assertNotNull(world.ui.homePet)
        withPet(atPilar = true)
        assertNull(world.ui.homePet, "with Grandma Pilar")
        human { it.copy(pet = null) }
        assertNull(world.ui.homePet, "no pet")
    }

    @Test
    fun petVerbInReachAndDisabledOnceCaredFor() = runTest {
        withPet(PetKind.CAT, "Mochi")
        petBedPlaced()
        hold(ItemIds.PET_TREAT)
        val world = home()
        world.onAction(WorldAction.Moved(Tile(4, 4)))

        val reach = assertNotNull(world.ui.inReach)
        assertEquals(Verb.Pet, reach.verb)
        assertNull(reach.blocked)
        assertEquals("5 min", reach.cost)

        world.onAction(WorldAction.Use)
        assertNotNull(world.ui.petCare)
        world.onAction(WorldAction.CarePet)
        assertEquals(Verb.Pet, world.ui.inReach?.verb)
        assertEquals("Cared today", world.ui.inReach?.blocked?.label)
        world.onAction(WorldAction.Use)
        assertNull(world.ui.petCare, "a blocked button toasts instead of opening")
        assertEquals("Mochi has been petted and fed today.", world.ui.toast?.message)
    }

    @Test
    fun aTapBesideThePetOpensTheSheetToo() = runTest {
        withPet()
        petBedPlaced()
        val world = home()
        world.onAction(WorldAction.Moved(Tile(4, 4)))
        world.onAction(WorldAction.UseAt(Tile(3, 4)))
        assertNotNull(world.ui.petCare)
    }

    // The care sheet.

    @Test
    fun theSheetListsTreatsThenFishThenMeatAndCareSendsCarePet() = runTest {
        withPet(PetKind.CAT, "Mochi")
        petBedPlaced()
        hold(ItemIds.PORK, 1)
        hold(ItemIds.TILAPIA, 3)
        hold(ItemIds.PET_TREAT, 2)
        hold(ItemIds.CHICKEN_MEAT, 1, Quality.SILVER)
        hold(ItemIds.TOMATO, 4)
        val world = home()
        world.onAction(WorldAction.Moved(Tile(4, 4)))
        world.onAction(WorldAction.Use)
        val sheet = assertNotNull(world.ui.petCare)

        assertEquals("Mochi", sheet.name)
        assertEquals("Cat", sheet.kindLine)
        assertEquals(
            listOf(ItemIds.PET_TREAT, ItemIds.TILAPIA, ItemIds.CHICKEN_MEAT, ItemIds.PORK),
            sheet.rows.map { it.itemId },
            "treats first, then fish, then meat; the tomato isn't pet food",
        )
        assertEquals(listOf(true, false, false, false), sheet.rows.map { it.selected })
        assertEquals("Item/Pet treat", sheet.rows.first().sprite)
        assertEquals("Feed and pet · 5 min", sheet.button)
        assertNull(sheet.blocked)

        world.onAction(WorldAction.SelectPetFood(ItemIds.TILAPIA, Quality.NORMAL))
        assertEquals(ItemIds.TILAPIA, world.ui.petCare?.rows?.single { it.selected }?.itemId)

        game.sent.clear()
        world.onAction(WorldAction.CarePet)
        assertEquals(listOf<Action>(Action.CarePet(ItemIds.TILAPIA, Quality.NORMAL)), game.sent.toList())
        assertEquals(engine.date.day, player.pet?.caredOn)
        assertEquals(2, player.inventory.count(ItemIds.TILAPIA))
        assertNull(world.ui.petCare, "the sheet closes")
        assertNotNull(world.ui.petEmote, "the love emote pops over the pet")
        assertEquals("Mochi purrs. Petted and fed today: happy.", world.ui.toast?.message)
        assertEquals(ToastType.Positive, world.ui.toast?.type)
        assertTrue(world.ui.homePet?.caredToday == true)
    }

    @Test
    fun aDogWagsInsteadOfPurring() = runTest {
        withPet(PetKind.DOG, "Bantay")
        petBedPlaced()
        hold(ItemIds.PET_TREAT)
        val world = home()
        world.onAction(WorldAction.Moved(Tile(4, 4)))
        world.onAction(WorldAction.Use)
        world.onAction(WorldAction.CarePet)
        assertEquals("Bantay wags. Petted and fed today: happy.", world.ui.toast?.message)
    }

    @Test
    fun withNothingToFeedTheButtonSaysSoAndSendsNothing() = runTest {
        withPet()
        petBedPlaced()
        val world = home()
        world.onAction(WorldAction.Moved(Tile(4, 4)))
        world.onAction(WorldAction.Use)
        val sheet = assertNotNull(world.ui.petCare)

        assertTrue(sheet.rows.isEmpty())
        assertEquals("No pet food", sheet.blocked)
        world.onAction(WorldAction.CarePet)
        assertTrue(game.sent.isEmpty())
        assertEquals("No pet food", world.ui.toast?.message)
        assertEquals(ToastType.Warning, world.ui.toast?.type)
    }

    @Test
    fun backClosesTheCareSheet() = runTest {
        withPet()
        petBedPlaced()
        val world = home()
        world.onAction(WorldAction.Moved(Tile(4, 4)))
        world.onAction(WorldAction.Use)
        world.onAction(WorldAction.Back)
        assertNull(world.ui.petCare)
        assertNull(world.ui.pause, "Back closed the sheet, it didn't open the menu")
    }

    // The cooperative and the Hardware Store.

    @Test
    fun theBaitTabSellsPetTreats() = runTest {
        human { it.copy(cash = 1_000) }
        at(Clock.at(9, 0))
        val world = world()
        world.onAction(WorldAction.Moved(COOP_DOOR))
        world.onAction(WorldAction.Use)
        world.onAction(WorldAction.Shop)
        world.onAction(WorldAction.ChooseCoopTab(CoopTab.Bait))

        assertEquals("Bait · Treats · Pantry", CoopTab.Bait.label)
        val treats = assertNotNull(world.ui.coop).treats
        assertEquals("Pet treat", treats.name)
        assertEquals("Item/Pet treat", treats.icon)
        assertEquals("${pesos(40)} each", treats.price)
        assertEquals("Have 0", treats.has)

        world.onAction(WorldAction.SetTreatAmount(3))
        assertEquals(pesos(120), world.ui.coop?.treats?.total)
        assertEquals(1, world.ui.coop?.bait?.quantity, "the bait stepper is its own")
        game.sent.clear()
        world.onAction(WorldAction.BuyPetTreat)

        assertEquals(listOf<Action>(Action.BuyPetTreat(3)), game.sent.toList())
        assertEquals(3, player.inventory.count(ItemIds.PET_TREAT))
        assertEquals("Have 3", world.ui.coop?.treats?.has)
        assertEquals(1, world.ui.coop?.treats?.quantity, "the stepper resets")
        assertEquals("Bought 3 pet treats for ${pesos(120)}.", world.ui.toast?.message)
    }

    @Test
    fun treatsNeedCash() = runTest {
        human { it.copy(cash = 10) }
        at(Clock.at(9, 0))
        val world = world()
        world.onAction(WorldAction.Moved(COOP_DOOR))
        world.onAction(WorldAction.Use)
        world.onAction(WorldAction.Shop)
        world.onAction(WorldAction.ChooseCoopTab(CoopTab.Bait))
        world.onAction(WorldAction.BuyPetTreat)
        assertEquals(0, player.inventory.count(ItemIds.PET_TREAT))
        assertEquals(ToastType.Warning, world.ui.toast?.type)
    }

    @Test
    fun theFurnitureTabListsThePetBedFor300() = runTest {
        human { it.copy(cash = 5_000) }
        at(Clock.at(8, 0))
        val world = world()
        world.onAction(WorldAction.Moved(STORE_DOOR))
        world.onAction(WorldAction.Use)
        world.onAction(WorldAction.Shop)
        world.onAction(WorldAction.ChooseStoreTab(StoreTab.Furniture))

        val row = assertNotNull(world.ui.store).rows.single { it.item == StoreItem.Furniture(FurnitureKind.PET_BED) }
        assertEquals("Pet bed", row.name)
        assertEquals(pesos(300), row.price)
        assertEquals("Furniture/Pet bed", row.sprite)
    }

    // The stray.

    private fun stray(kind: PetKind = PetKind.DOG) = human {
        it.copy(pet = null, strayOffer = kind, strayAnswered = false)
    }

    @Test
    fun theMorningCardNamesTheStrayThenItsCardFollows() = runTest {
        stray(PetKind.DOG)
        val world = world()
        assertNull(world.ui.stray.takeIf { world.ui.morning != null }, "none over the morning card")

        game.act(Action.Sleep)
        assertEquals("A stray dog is waiting by your door.", world.ui.morning?.today?.first())
        assertNull(world.ui.stray, "the card waits for the morning card to go")
        assertTrue(world.ui.night != null)
        world.onAction(WorldAction.DismissNight)
        assertNull(world.ui.stray)
        world.onAction(WorldAction.DismissMorning)

        val card = assertNotNull(world.ui.stray)
        assertEquals("Pet/Dog", card.sprite)
        assertEquals("A stray dog is waiting by your door.", card.title)
        assertEquals("Bantay", card.name, "prefilled with the default")
        assertEquals("Name it", card.adopt)
        assertEquals("Not now", card.later)
        assertNull(card.note)
        assertTrue(world.ui.holdsWalking, "the card holds walking")
    }

    @Test
    fun nameItSendsAdoptStrayAndTheDogIsHome() = runTest {
        stray(PetKind.DOG)
        val world = world()
        game.sent.clear()
        assertNotNull(world.ui.stray)
        world.onAction(WorldAction.SetStrayName("Rex"))
        assertEquals("Rex", world.ui.stray?.name)
        world.onAction(WorldAction.AdoptStray)

        assertEquals(listOf<Action>(Action.AdoptStray("Rex")), game.sent.toList())
        assertEquals("Rex", player.pet?.name)
        assertEquals(PetKind.DOG, player.pet?.kind)
        assertNull(world.ui.stray)
        assertEquals("Rex is home.", world.ui.toast?.message)
        assertEquals(ToastType.Positive, world.ui.toast?.type)
    }

    @Test
    fun aRefusedNameShowsUnderTheField() = runTest {
        stray(PetKind.CAT)
        val world = world()
        world.onAction(WorldAction.SetStrayName("R2D2!"))
        world.onAction(WorldAction.AdoptStray)

        assertNull(player.pet)
        assertEquals("Use 1 to 16 letters and spaces.", world.ui.stray?.error)
        world.onAction(WorldAction.SetStrayName("Rey"))
        assertNull(world.ui.stray?.error, "typing clears it")
    }

    @Test
    fun notNowKeepsTheOfferAndTheCardComesBackWithALastCall() = runTest {
        stray(PetKind.DOG)
        val world = world()
        game.sent.clear()
        world.onAction(WorldAction.PostponeStray)

        assertNull(world.ui.stray, "away for today")
        assertTrue(game.sent.isEmpty(), "nothing is sent the first time")
        assertEquals(PetKind.DOG, player.strayOffer)
        assertFalse(player.strayAnswered)

        game.act(Action.Sleep)
        world.onAction(WorldAction.DismissNight)
        assertEquals("A stray dog is waiting by your door.", world.ui.morning?.today?.first())
        world.onAction(WorldAction.DismissMorning)
        val again = assertNotNull(world.ui.stray, "back the next morning")
        assertEquals("It won't wait another day.", again.note)

        game.sent.clear()
        world.onAction(WorldAction.PostponeStray)
        assertEquals(listOf<Action>(Action.DeclineStray), game.sent.toList())
        assertNull(player.strayOffer)
        assertTrue(player.strayAnswered)
        assertNull(player.pet)
        assertNull(world.ui.stray)
    }

    // The morning.

    private fun cardOf(player: Player) =
        MorningCard("Dry 5", WeatherIcon.Clear, "Clear", listOf("Payday")).withPet(player, engine.date)

    @Test
    fun theDogDigsUpAnAmethystAndTheCatBringsATilapia() {
        val dog = player.copy(
            pet = Pet(PetKind.DOG, "Bantay", lastCaredOn = 1),
            morning = MorningSummary(engine.date, petFind = ItemIds.AMETHYST),
        )
        assertEquals(listOf("Bantay dug up an amethyst."), dog.petMorningLines(engine.date))
        val cat = player.copy(
            pet = Pet(PetKind.CAT, "Mochi", lastCaredOn = 1),
            morning = MorningSummary(engine.date, petFind = ItemIds.TILAPIA),
        )
        assertEquals(listOf("Mochi brought you a tilapia."), cat.petMorningLines(engine.date))
        assertEquals(
            listOf("Mochi brought you a tilapia.", "Payday"),
            cardOf(cat).today,
        )
        val copper = dog.copy(morning = MorningSummary(engine.date, petFind = ItemIds.COPPER_ORE))
        assertEquals(listOf("Bantay dug up a copper ore."), copper.petMorningLines(engine.date))
    }

    @Test
    fun yesterdaysFindIsNotToday() {
        val old = player.copy(
            pet = Pet(PetKind.DOG, "Bantay", lastCaredOn = 1),
            morning = MorningSummary(engine.date, petFind = ItemIds.AMETHYST),
        )
        assertEquals(emptyList(), old.petMorningLines(GameDate(engine.date.day + 1)))
    }

    @Test
    fun theChoreLineComesFirstThenThePet() {
        val married = player.copy(
            pet = Pet(PetKind.CAT, "Mochi", lastCaredOn = 1),
            spouse = Spouse("ivy", engine.date, RingTier.SIMPLE, movedIn = true),
            morning = MorningSummary(engine.date, ChoreResult(Chore.WATER_CROPS, done = 3), ItemIds.TILAPIA),
        )
        val card = MorningCard("Dry 5", WeatherIcon.Clear, "Clear", emptyList())
            .withPet(married, engine.date)
            .withChore(married, engine.date)
        assertEquals(2, card.today.size)
        assertTrue(card.today.first().startsWith("Ivy"))
        assertEquals("Mochi brought you a tilapia.", card.today.last())
    }

    @Test
    fun aPetWithPilarIsSaidEveryMorningWhileItStays() = runTest {
        withPet(PetKind.CAT, "Mochi", atPilar = true)
        val world = world()
        game.act(Action.Sleep)
        val line = "Mochi is staying with Grandma Pilar. Bring a pet treat to take Mochi home."
        assertTrue(line in world.ui.morning?.today.orEmpty(), "${world.ui.morning?.today}")
        world.onAction(WorldAction.DismissNight)
        world.onAction(WorldAction.DismissMorning)
        game.act(Action.Sleep)
        assertTrue(line in world.ui.morning?.today.orEmpty(), "again the next morning")
    }

    // Pilar.

    private suspend fun TestScope.talkingToPilar(): WorldViewModel {
        at(Clock.at(8, 0))
        val world = world()
        world.onAction(WorldAction.Moved(Tile(2, 3)))
        world.onAction(WorldAction.Use)
        assertEquals("pilar", world.ui.talk?.villagerId)
        game.sent.clear()
        return world
    }

    @Test
    fun pilarOffersToGiveThePetBackForATreat() = runTest {
        withPet(PetKind.CAT, "Mochi", atPilar = true)
        val world = talkingToPilar()
        val talk = assertNotNull(world.ui.talk)

        assertEquals("Take Mochi home", talk.takeHome)
        assertEquals("Needs a pet treat", talk.takeHomeBlocked)
        world.onAction(WorldAction.TakePetHome)
        assertTrue(game.sent.isEmpty(), "Disabled sends nothing")
        assertTrue(player.pet?.atPilar == true)

        hold(ItemIds.PET_TREAT, 1)
        assertNull(world.ui.talk?.takeHomeBlocked)
        world.onAction(WorldAction.TakePetHome)
        assertEquals(listOf<Action>(Action.BringPetHome), game.sent.toList())
        assertFalse(player.pet?.atPilar == true)
        assertEquals(engine.date.day, player.pet?.caredOn, "bringing it home counts as care")
        assertEquals(0, player.inventory.count(ItemIds.PET_TREAT))
        assertEquals("Mochi is home again.", world.ui.toast?.message)
        assertNull(world.ui.talk?.takeHome, "nothing left to take")
    }

    @Test
    fun noButtonWhileThePetIsHomeOrForAnyoneElse() = runTest {
        withPet()
        assertNull(talkingToPilar().ui.talk?.takeHome)
        withPet(atPilar = true)
        assertNull(player.takeHomeButton("rudy"))
    }

    // The People app.

    @Test
    fun theFamilyGroupHasTheSpouseThenThePet() = runTest {
        human {
            it.copy(
                pet = Pet(PetKind.DOG, "Bantay", caredOn = engine.date.day, lastCaredOn = engine.date.day),
                spouse = Spouse("ivy", engine.date, RingTier.SIMPLE, movedIn = true),
                friendship = it.friendship + ("ivy" to Friendship(1_000, met = true)),
            )
        }
        val people = engine.phonePeople(player, PeopleTab.All, null)

        assertEquals(listOf(FamilyKind.Spouse, FamilyKind.Pet), people.family.map { it.kind })
        val spouse = people.family.first()
        assertEquals("Ivy", spouse.title)
        assertEquals("ivy", spouse.villagerId)
        assertEquals("Married · since Dry 1", spouse.line)
        val pet = people.family.last()
        assertEquals("Bantay", pet.title)
        assertEquals("Dog", pet.line)
        assertEquals("Pet/Dog", pet.sprite)
        assertEquals("Cared today", pet.status)
        assertTrue(people.rows.any { it.villagerId == "ivy" }, "the spouse stays in the list too")
        assertTrue(engine.phonePeople(player, PeopleTab.Shops, null).family.isEmpty(), "the All tab only")
    }

    @Test
    fun thePetsStatusCountsTheDaysSinceCareAndSaysWhenItIsWithPilar() {
        val today = 10
        val pet = Pet(PetKind.CAT, "Mochi", caredOn = 8, lastCaredOn = 8)
        assertEquals("2 days since care", petStatus(pet, today))
        assertEquals("1 day since care", petStatus(pet.copy(caredOn = 9, lastCaredOn = 9), today))
        assertEquals("Cared today", petStatus(pet.copy(caredOn = 10, lastCaredOn = 10), today))
        assertEquals(
            "Home since today",
            petStatus(pet.copy(caredOn = null, lastCaredOn = 10).copy(caredOn = null), today),
        )
        assertEquals("With Grandma Pilar", petStatus(pet.copy(atPilar = true), today))
    }

    @Test
    fun noFamilyNoGroup() = runTest {
        human { it.copy(pet = null, spouse = null) }
        assertTrue(engine.phonePeople(player, PeopleTab.All, null).family.isEmpty())
        withPet(atPilar = true)
        val family = engine.phonePeople(player, PeopleTab.All, null).family
        assertEquals("With Grandma Pilar", family.single().status)
    }

    private companion object {
        val HOUSE_DOOR = Tile(6, 2)
        val STORE_DOOR = Tile(4, 0)
        val COOP_DOOR = Tile(9, 0)
    }
}
